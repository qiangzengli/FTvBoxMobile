package main

import (
	"bytes"
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"path/filepath"
	"strings"
	"testing"
	"time"
)

func TestAccountAndSync(t *testing.T) {
	path := filepath.Join(t.TempDir(), "fbox.db")
	db, err := openDB(path)
	if err != nil {
		t.Fatal(err)
	}
	defer func() { db.Close() }()
	service := newService(db)
	call := client(t, service.routes())
	credentials := credentials{"  Alice.1  ", "correct-horse"}
	var phone, tv, other, renewed sessionInfo
	call("/v1/auth/register", "", credentials, 201, &phone)
	call("/v1/auth/register", "", credentials, 409, nil)
	call("/v1/auth/login", "", map[string]string{"username": "Alice.1", "password": "wrong"}, 401, nil)
	call("/v1/auth/login", "", credentials, 200, &tv)
	call("/v1/auth/register", "", map[string]string{"username": "bob", "password": "password-2"}, 201, &other)
	if phone.ID != tv.ID || phone.Token == tv.Token || other.ID == tv.ID || phone.Username != "alice.1" {
		t.Fatal("unexpected account identity or session")
	}

	record := "w:" + strings.Repeat("a", 64)
	query := "s:" + strings.Repeat("b", 64)
	progress := "p:" + strings.Repeat("c", 32)
	config := "config:api_url"
	watchValue := `{"time":102,"data":{"name":"Episode"}}`
	searchValue := `{"title":"电影","time":103}`
	position := "23140"
	configValue := `"https://example.com/subscription.json"`
	var result syncResponse
	sync := func(token string, cursor int64, changes ...mutation) syncResponse {
		t.Helper()
		result = syncResponse{}
		call("/v1/sync", token, syncRequest{cursor, changes}, 200, &result)
		return result
	}
	uploaded := sync(phone.Token, 0,
		mutation{record, 0, &watchValue}, mutation{query, 0, &searchValue},
		mutation{progress, 0, &position}, mutation{config, 0, &configValue})
	if uploaded.Cursor != 4 || len(uploaded.Entries) != 4 || uploaded.More {
		t.Fatalf("unexpected upload: %+v", uploaded)
	}
	downloaded := sync(tv.Token, 0)
	if downloaded.Cursor != 4 || *downloaded.Entries[0].Value != watchValue || *downloaded.Entries[2].Value != position {
		t.Fatalf("unexpected download: %+v", downloaded)
	}
	isolated := sync(other.Token, 0)
	if isolated.Cursor != 0 || len(isolated.Entries) != 0 {
		t.Fatal("another account could read data")
	}
	deleted := sync(phone.Token, 4, mutation{record, 1, nil})
	if deleted.Cursor != 5 || len(deleted.Entries) != 1 || deleted.Entries[0].Value != nil {
		t.Fatalf("delete was not stored: %+v", deleted)
	}
	newQuery := "s:" + strings.Repeat("d", 64)
	conflict := sync(tv.Token, 4, mutation{record, 1, &watchValue}, mutation{newQuery, 0, &searchValue})
	if conflict.Cursor != 5 || len(conflict.Entries) != 1 || conflict.Entries[0].Value != nil {
		t.Fatal("stale client resurrected a deleted record")
	}
	merged := sync(tv.Token, 5, mutation{newQuery, 0, &searchValue})
	if merged.Cursor != 6 || len(merged.Entries) != 1 || merged.Entries[0].Key != newQuery {
		t.Fatal("independent offline change was lost")
	}
	retry := sync(tv.Token, 5, mutation{newQuery, 0, &searchValue})
	if retry.Cursor != 6 || len(retry.Entries) != 1 || retry.Entries[0].Revision != 6 {
		t.Fatal("retry wrote another revision")
	}
	call("/v1/sync", phone.Token, syncRequest{99, nil}, 409, nil)
	invalid := "unquoted"
	call("/v1/sync", phone.Token, syncRequest{6, []mutation{{config, 4, &invalid}}}, 400, nil)
	call("/v1/account/password", phone.Token, map[string]string{
		"password": credentials.Password, "new_password": "replacement-password",
	}, 200, &renewed)
	call("/v1/sync", tv.Token, syncRequest{}, 401, nil)
	call("/v1/sync", phone.Token, syncRequest{}, 401, nil)
	call("/v1/auth/login", "", credentials, 401, nil)
	db.Close()
	db, err = openDB(path)
	if err != nil {
		t.Fatal(err)
	}
	service = newService(db)
	call = client(t, service.routes())
	persisted := sync(renewed.Token, 0)
	if persisted.Cursor != 6 || len(persisted.Entries) != 5 {
		t.Fatalf("data did not survive restart: %+v", persisted)
	}
	call("/v1/auth/logout", renewed.Token, nil, 200, nil)
	call("/v1/sync", renewed.Token, syncRequest{}, 401, nil)
	service.now = func() time.Time { return time.Now().Add(sessionLifetime + time.Hour) }
	call("/v1/sync", other.Token, syncRequest{}, 401, nil)
}

func TestSyncPages(t *testing.T) {
	db, err := openDB(filepath.Join(t.TempDir(), "fbox.db"))
	if err != nil {
		t.Fatal(err)
	}
	defer db.Close()
	call := client(t, newService(db).routes())
	var session sessionInfo
	call("/v1/auth/register", "", credentials{"pagination", "correct-horse"}, 201, &session)
	value := "1000"
	for page := 0; page < 3; page++ {
		changes := make([]mutation, 32)
		for i := range changes {
			changes[i] = mutation{"p:" + strings.Repeat(string("abcdef"[page]), 30) +
				string("0123456789abcdef"[i/16]) + string("0123456789abcdef"[i%16]), 0, &value}
		}
		var response syncResponse
		call("/v1/sync", session.Token, syncRequest{int64(page * 32), changes}, 200, &response)
		if len(response.Entries) != 32 || response.Cursor != int64((page+1)*32) {
			t.Fatal("batch did not apply")
		}
	}
	var response syncResponse
	call("/v1/sync", session.Token, syncRequest{}, 200, &response)
	if !response.More || len(response.Entries) != 64 || response.Cursor != 64 {
		t.Fatalf("first page: %+v", response)
	}
	call("/v1/sync", session.Token, syncRequest{response.Cursor, nil}, 200, &response)
	if response.More || len(response.Entries) != 32 || response.Cursor != 96 {
		t.Fatalf("second page: %+v", response)
	}
}

func client(t *testing.T, handler http.Handler) func(string, string, any, int, any) {
	t.Helper()
	return func(path, token string, body any, status int, result any) {
		t.Helper()
		data, err := json.Marshal(body)
		if err != nil {
			t.Fatal(err)
		}
		request := httptest.NewRequest(http.MethodPost, path, bytes.NewReader(data))
		request.Header.Set("Authorization", "Bearer "+token)
		response := httptest.NewRecorder()
		handler.ServeHTTP(response, request)
		if response.Code != status {
			t.Fatalf("%s: got %d, expected %d, %s", path, response.Code, status, response.Body)
		}
		if result != nil {
			if err := json.Unmarshal(response.Body.Bytes(), result); err != nil {
				t.Fatal(err)
			}
		}
	}
}
