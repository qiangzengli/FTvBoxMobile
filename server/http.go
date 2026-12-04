package main

import (
	"database/sql"
	"encoding/json"
	"errors"
	"io"
	"log"
	"net/http"
	"time"
)

type service struct {
	db                 *sql.DB
	now                func() time.Time
	authGate           chan struct{}
	limits             *rateLimiter
	trustLoopbackProxy bool
}

func newService(db *sql.DB) *service {
	return &service{db: db, now: time.Now, authGate: make(chan struct{}, 2), limits: newRateLimiter()}
}

func (s *service) routes() http.Handler {
	routes := map[string]func(http.ResponseWriter, *http.Request) error{
		"/healthz":             s.health,
		"/v1/auth/register":    s.register,
		"/v1/auth/login":       s.login,
		"/v1/auth/logout":      s.logout,
		"/v1/account/password": s.changePassword,
		"/v1/sync":             s.sync,
	}
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Cache-Control", "no-store")
		w.Header().Set("X-Content-Type-Options", "nosniff")
		handle, ok := routes[r.URL.Path]
		if !ok {
			respond(w, 404, apiError{Code: "not_found"})
			return
		}
		method := http.MethodPost
		if r.URL.Path == "/healthz" {
			method = http.MethodGet
		}
		if r.Method != method {
			w.Header().Set("Allow", method)
			respond(w, 405, apiError{Code: "method_not_allowed"})
			return
		}
		if err := handle(w, r); err != nil {
			var known apiError
			if errors.As(err, &known) {
				respond(w, known.status, known)
			} else {
				log.Printf("%s: %v", r.URL.Path, err)
				respond(w, 500, apiError{Code: "server_error"})
			}
		}
	})
}

type apiError struct {
	status int
	Code   string `json:"error"`
}

func (e apiError) Error() string { return e.Code }

func decode(w http.ResponseWriter, r *http.Request, target any, limit int64) error {
	reader := http.MaxBytesReader(w, r.Body, limit)
	defer reader.Close()
	decoder := json.NewDecoder(reader)
	decoder.DisallowUnknownFields()
	err := decoder.Decode(target)
	if err == nil {
		if err = decoder.Decode(new(any)); err == io.EOF {
			return nil
		}
	}
	var tooLarge *http.MaxBytesError
	if errors.As(err, &tooLarge) {
		return apiError{413, "body_too_large"}
	}
	return apiError{400, "invalid_json"}
}

func respond(w http.ResponseWriter, status int, body any) {
	w.Header().Set("Content-Type", "application/json; charset=utf-8")
	w.WriteHeader(status)
	encoder := json.NewEncoder(w)
	encoder.SetEscapeHTML(false)
	_ = encoder.Encode(body)
}

func (s *service) health(w http.ResponseWriter, r *http.Request) error {
	if err := s.db.PingContext(r.Context()); err != nil {
		return apiError{503, "unavailable"}
	}
	respond(w, 200, map[string]string{"status": "ok"})
	return nil
}
