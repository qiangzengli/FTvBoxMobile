package main

import (
	"database/sql"
	"encoding/json"
	"errors"
	"net/http"
	"regexp"
)

const pageSize = 64

var entryKey = regexp.MustCompile(`^(config:[a-zA-Z0-9_.-]{1,80}|[wcs]:[a-f0-9]{64}|p:[a-f0-9]{32})$`)

type mutation struct {
	Key   string  `json:"key"`
	Base  int64   `json:"base"`
	Value *string `json:"value"`
}

type entry struct {
	Key      string  `json:"key"`
	Revision int64   `json:"revision"`
	Value    *string `json:"value"`
}

type syncRequest struct {
	Cursor  int64      `json:"cursor"`
	Changes []mutation `json:"changes"`
}

type syncResponse struct {
	Cursor  int64   `json:"cursor"`
	More    bool    `json:"more"`
	Entries []entry `json:"entries"`
}

func (s *service) sync(w http.ResponseWriter, r *http.Request) error {
	ctx := r.Context()
	digest, err := tokenHash(r)
	if err != nil {
		return err
	}
	var request syncRequest
	if err := decode(w, r, &request, 8<<20); err != nil {
		return err
	}
	if request.Cursor < 0 || len(request.Changes) > 32 {
		return apiError{400, "invalid_sync"}
	}
	seen := make(map[string]bool, len(request.Changes))
	for _, change := range request.Changes {
		if !entryKey.MatchString(change.Key) || seen[change.Key] || change.Base < 0 || change.Base > request.Cursor {
			return apiError{400, "invalid_sync"}
		}
		seen[change.Key] = true
		if change.Value != nil && (len(*change.Value) > 64<<10 || !json.Valid([]byte(*change.Value))) {
			return apiError{400, "invalid_entry"}
		}
	}

	tx, err := s.db.BeginTx(ctx, nil)
	if err != nil {
		return err
	}
	defer tx.Rollback()
	var id string
	var revision int64
	err = tx.QueryRowContext(ctx, `SELECT a.id,a.revision FROM account a
		JOIN session s ON a.id=s.account_id WHERE s.token=? AND s.expires>?`,
		digest, s.now().Unix()).Scan(&id, &revision)
	if errors.Is(err, sql.ErrNoRows) {
		return unauthorized
	}
	if err != nil {
		return err
	}
	if request.Cursor > revision {
		return apiError{409, "sync_reset_required"}
	}
	previous := revision
	// Pull stale clients forward before accepting writes so they can distinguish
	// conflicting remote edits from their own acknowledged changes.
	for _, change := range request.Changes {
		if request.Cursor != previous {
			break
		}
		var stored entry
		err := tx.QueryRowContext(ctx, "SELECT revision,value FROM entry WHERE account_id=? AND key=?", id, change.Key).
			Scan(&stored.Revision, &stored.Value)
		if err != nil && !errors.Is(err, sql.ErrNoRows) {
			return err
		}
		if stored.Revision != change.Base || sameValue(stored.Value, change.Value) {
			continue
		}
		revision++
		if _, err := tx.ExecContext(ctx, `INSERT INTO entry VALUES(?,?,?,?)
			ON CONFLICT(account_id,key) DO UPDATE SET revision=excluded.revision,value=excluded.value`,
			id, change.Key, revision, change.Value); err != nil {
			return err
		}
	}
	if revision != previous {
		var active, total, bytes int
		err = tx.QueryRowContext(ctx, `SELECT COUNT(value), COUNT(*),
			COALESCE(SUM(length(CAST(value AS BLOB))),0) FROM entry WHERE account_id=?`, id).
			Scan(&active, &total, &bytes)
		if err != nil {
			return err
		}
		if active > 24000 || total > 240000 || bytes > 48<<20 {
			return apiError{413, "account_storage_full"}
		}
		if _, err := tx.ExecContext(ctx, "UPDATE account SET revision=? WHERE id=?", revision, id); err != nil {
			return err
		}
	}
	response := syncResponse{Cursor: request.Cursor, Entries: make([]entry, 0, pageSize)}
	rows, err := tx.QueryContext(ctx, `SELECT key,revision,value FROM entry WHERE account_id=? AND revision>?
		ORDER BY revision LIMIT ?`, id, request.Cursor, pageSize+1)
	if err != nil {
		return err
	}
	defer rows.Close()
	for rows.Next() {
		if len(response.Entries) == pageSize {
			response.More = true
			break
		}
		var row entry
		if err := rows.Scan(&row.Key, &row.Revision, &row.Value); err != nil {
			return err
		}
		response.Entries = append(response.Entries, row)
		response.Cursor = row.Revision
	}
	if err := rows.Err(); err != nil {
		return err
	}
	if err := rows.Close(); err != nil {
		return err
	}
	if !response.More {
		response.Cursor = revision
	}
	if err := tx.Commit(); err != nil {
		return err
	}
	respond(w, 200, response)
	return nil
}

func sameValue(first, second *string) bool {
	if first == nil || second == nil {
		return first == second
	}
	return *first == *second
}
