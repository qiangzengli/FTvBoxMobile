package main

import (
	"context"
	"crypto/rand"
	"crypto/sha256"
	"crypto/subtle"
	"database/sql"
	"encoding/hex"
	"errors"
	"net"
	"net/http"
	"regexp"
	"strings"
	"sync"
	"time"
	"unicode/utf8"

	"github.com/mattn/go-sqlite3"
	"golang.org/x/crypto/argon2"
)

const sessionLifetime = 90 * 24 * time.Hour

var (
	validUsername = regexp.MustCompile(`^[a-z0-9][a-z0-9_.-]{2,31}$`)
	unauthorized  = apiError{401, "session_expired"}
	badPassword   = apiError{401, "invalid_credentials"}
)

type credentials struct {
	Username string `json:"username"`
	Password string `json:"password"`
}

type sessionInfo struct {
	ID       string `json:"id"`
	Username string `json:"username"`
	Token    string `json:"token"`
}

type rateBucket struct {
	until time.Time
	count int
}

type rateLimiter struct {
	mu      sync.Mutex
	buckets map[string]rateBucket
	sweep   time.Time
}

func newRateLimiter() *rateLimiter {
	return &rateLimiter{buckets: make(map[string]rateBucket)}
}

func (lim *rateLimiter) allow(now time.Time, key string, max int) bool {
	lim.mu.Lock()
	defer lim.mu.Unlock()
	if !lim.sweep.After(now) {
		for name, bucket := range lim.buckets {
			if !bucket.until.After(now) {
				delete(lim.buckets, name)
			}
		}
		lim.sweep = now.Add(time.Minute)
	}
	bucket, exists := lim.buckets[key]
	if !exists && len(lim.buckets) >= 10000 {
		return false
	}
	if !bucket.until.After(now) {
		bucket = rateBucket{until: now.Add(time.Minute)}
	}
	if bucket.count >= max {
		return false
	}
	bucket.count++
	lim.buckets[key] = bucket
	return true
}

func (s *service) beginAuth(r *http.Request, name string) error {
	host, _, err := net.SplitHostPort(r.RemoteAddr)
	if err != nil {
		host = r.RemoteAddr
	}
	if ip := net.ParseIP(host); s.trustLoopbackProxy && ip.IsLoopback() {
		if forwarded := net.ParseIP(r.Header.Get("X-Real-IP")); forwarded != nil {
			host = forwarded.String()
		}
	}
	now := s.now()
	if !s.limits.allow(now, "ip:"+host, 60) || !s.limits.allow(now, "user:"+name, 10) {
		return apiError{429, "try_later"}
	}
	select {
	case s.authGate <- struct{}{}:
		return nil
	default:
		return apiError{429, "try_later"}
	}
}

func hashPassword(password string, salt []byte) []byte {
	return argon2.IDKey([]byte(password), salt, 3, 64*1024, 2, 32)
}

func goodPassword(password string) bool {
	return utf8.RuneCountInString(password) >= 8 && len(password) <= 256
}

func readCredentials(w http.ResponseWriter, r *http.Request) (credentials, error) {
	var c credentials
	err := decode(w, r, &c, 2048)
	c.Username = strings.ToLower(strings.TrimSpace(c.Username))
	if err == nil && !validUsername.MatchString(c.Username) {
		err = apiError{400, "invalid_username"}
	}
	return c, err
}

func (s *service) register(w http.ResponseWriter, r *http.Request) error {
	c, err := readCredentials(w, r)
	if err != nil {
		return err
	}
	if !goodPassword(c.Password) {
		return apiError{400, "invalid_password"}
	}
	if err := s.beginAuth(r, c.Username); err != nil {
		return err
	}
	defer func() { <-s.authGate }()
	var salt, id [16]byte
	if _, err := rand.Read(salt[:]); err != nil {
		return err
	}
	if _, err := rand.Read(id[:]); err != nil {
		return err
	}
	hash := hashPassword(c.Password, salt[:])
	tx, err := s.db.BeginTx(r.Context(), nil)
	if err != nil {
		return err
	}
	defer tx.Rollback()
	accountID := hex.EncodeToString(id[:])
	_, err = tx.ExecContext(r.Context(), "INSERT INTO account(id,username,salt,password) VALUES(?,?,?,?)",
		accountID, c.Username, salt[:], hash)
	if err != nil {
		var sqliteErr sqlite3.Error
		if errors.As(err, &sqliteErr) && sqliteErr.ExtendedCode == sqlite3.ErrConstraintUnique {
			return apiError{409, "username_taken"}
		}
		return err
	}
	return s.finishSession(w, r.Context(), tx, accountID, c.Username, 201)
}

func (s *service) login(w http.ResponseWriter, r *http.Request) error {
	c, err := readCredentials(w, r)
	if err != nil {
		return err
	}
	if len(c.Password) > 256 || c.Password == "" {
		return badPassword
	}
	if err := s.beginAuth(r, c.Username); err != nil {
		return err
	}
	defer func() { <-s.authGate }()
	var id string
	var salt, hash []byte
	err = s.db.QueryRowContext(r.Context(), "SELECT id,salt,password FROM account WHERE username=?", c.Username).
		Scan(&id, &salt, &hash)
	if errors.Is(err, sql.ErrNoRows) {
		salt, hash = make([]byte, 16), make([]byte, 32)
	} else if err != nil {
		return err
	}
	if subtle.ConstantTimeCompare(hashPassword(c.Password, salt), hash) != 1 || id == "" {
		return badPassword
	}
	tx, err := s.db.BeginTx(r.Context(), nil)
	if err != nil {
		return err
	}
	defer tx.Rollback()
	var current []byte
	if err := tx.QueryRowContext(r.Context(), "SELECT password FROM account WHERE id=?", id).Scan(&current); err != nil {
		return err
	}
	if subtle.ConstantTimeCompare(hash, current) != 1 {
		return badPassword
	}
	return s.finishSession(w, r.Context(), tx, id, c.Username, 200)
}

func (s *service) finishSession(w http.ResponseWriter, ctx context.Context, tx *sql.Tx, id, username string, status int) error {
	var token [32]byte
	if _, err := rand.Read(token[:]); err != nil {
		return err
	}
	now := s.now()
	digest := sha256.Sum256(token[:])
	if _, err := tx.ExecContext(ctx, "DELETE FROM session WHERE expires<=?", now.Unix()); err != nil {
		return err
	}
	// Keep up to twenty live devices for one account.
	if _, err := tx.ExecContext(ctx, `DELETE FROM session WHERE account_id=? AND rowid NOT IN
		(SELECT rowid FROM session WHERE account_id=? ORDER BY rowid DESC LIMIT 19)`, id, id); err != nil {
		return err
	}
	if _, err := tx.ExecContext(ctx, "INSERT INTO session VALUES(?,?,?)",
		digest[:], id, now.Add(sessionLifetime).Unix()); err != nil {
		return err
	}
	if err := tx.Commit(); err != nil {
		return err
	}
	respond(w, status, sessionInfo{id, username, hex.EncodeToString(token[:])})
	return nil
}

func tokenHash(r *http.Request) ([]byte, error) {
	token, ok := strings.CutPrefix(r.Header.Get("Authorization"), "Bearer ")
	if !ok || len(token) != 64 {
		return nil, unauthorized
	}
	raw, err := hex.DecodeString(token)
	if err != nil {
		return nil, unauthorized
	}
	digest := sha256.Sum256(raw)
	return digest[:], nil
}

func (s *service) logout(w http.ResponseWriter, r *http.Request) error {
	digest, err := tokenHash(r)
	if err != nil {
		return err
	}
	if _, err := s.db.ExecContext(r.Context(), "DELETE FROM session WHERE token=?", digest); err != nil {
		return err
	}
	respond(w, 200, struct{}{})
	return nil
}

func (s *service) changePassword(w http.ResponseWriter, r *http.Request) error {
	ctx := r.Context()
	digest, err := tokenHash(r)
	if err != nil {
		return err
	}
	var body struct {
		Password    string `json:"password"`
		NewPassword string `json:"new_password"`
	}
	if err := decode(w, r, &body, 2048); err != nil {
		return err
	}
	if !goodPassword(body.NewPassword) {
		return apiError{400, "invalid_password"}
	}
	if body.Password == "" || len(body.Password) > 256 {
		return apiError{403, "incorrect_password"}
	}
	var id, username string
	var salt, oldHash []byte
	err = s.db.QueryRowContext(ctx, `SELECT a.id,a.username,a.salt,a.password FROM account a
		JOIN session s ON a.id=s.account_id WHERE s.token=? AND s.expires>?`,
		digest, s.now().Unix()).Scan(&id, &username, &salt, &oldHash)
	if errors.Is(err, sql.ErrNoRows) {
		return unauthorized
	}
	if err != nil {
		return err
	}
	if err := s.beginAuth(r, username); err != nil {
		return err
	}
	defer func() { <-s.authGate }()
	if subtle.ConstantTimeCompare(hashPassword(body.Password, salt), oldHash) != 1 {
		return apiError{403, "incorrect_password"}
	}
	if _, err := rand.Read(salt); err != nil {
		return err
	}
	newHash := hashPassword(body.NewPassword, salt)
	tx, err := s.db.BeginTx(ctx, nil)
	if err != nil {
		return err
	}
	defer tx.Rollback()
	result, err := tx.ExecContext(ctx, `UPDATE account SET salt=?, password=? WHERE id=? AND password=?
		AND EXISTS (SELECT 1 FROM session WHERE token=? AND expires>?)`, salt, newHash, id, oldHash, digest, s.now().Unix())
	if err != nil {
		return err
	}
	if n, err := result.RowsAffected(); err != nil {
		return err
	} else if n != 1 {
		return unauthorized
	}
	if _, err := tx.ExecContext(ctx, "DELETE FROM session WHERE account_id=?", id); err != nil {
		return err
	}
	return s.finishSession(w, ctx, tx, id, username, 200)
}
