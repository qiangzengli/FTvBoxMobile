package main

import (
	"context"
	"database/sql"
	"errors"
	"log"
	"net/http"
	"net/url"
	"os"
	"os/signal"
	"path/filepath"
	"syscall"
	"time"

	_ "github.com/mattn/go-sqlite3"
)

func main() {
	if err := run(); err != nil {
		log.Fatal(err)
	}
}

func run() error {
	path := env("FBOX_DB", "data/fbox.db")
	db, err := openDB(path)
	if err != nil {
		return err
	}
	defer db.Close()
	service := newService(db)
	service.trustLoopbackProxy = os.Getenv("FBOX_TRUST_LOOPBACK_PROXY") == "true"
	server := &http.Server{
		Addr: env("FBOX_ADDR", "127.0.0.1:8080"), Handler: service.routes(),
		ReadHeaderTimeout: 5 * time.Second, ReadTimeout: 25 * time.Second,
		WriteTimeout: 30 * time.Second, IdleTimeout: time.Minute, MaxHeaderBytes: 16 << 10,
	}
	cert, key := os.Getenv("FBOX_TLS_CERT"), os.Getenv("FBOX_TLS_KEY")
	if (cert == "") != (key == "") {
		return errors.New("FBOX_TLS_CERT and FBOX_TLS_KEY must be set together")
	}
	ctx, stop := signal.NotifyContext(context.Background(), os.Interrupt, syscall.SIGTERM)
	defer stop()
	done := make(chan error, 1)
	go func() {
		log.Printf("Listening on %s", server.Addr)
		if cert != "" {
			done <- server.ListenAndServeTLS(cert, key)
		} else {
			done <- server.ListenAndServe()
		}
	}()
	select {
	case err = <-done:
		return err
	case <-ctx.Done():
		shutdown, cancel := context.WithTimeout(context.Background(), 10*time.Second)
		defer cancel()
		return server.Shutdown(shutdown)
	}
}

func env(key, fallback string) string {
	if value := os.Getenv(key); value != "" {
		return value
	}
	return fallback
}

func openDB(path string) (*sql.DB, error) {
	path, err := filepath.Abs(path)
	if err != nil {
		return nil, err
	}
	if err := os.MkdirAll(filepath.Dir(path), 0700); err != nil {
		return nil, err
	}
	file, err := os.OpenFile(path, os.O_CREATE|os.O_RDWR, 0600)
	if err != nil {
		return nil, err
	}
	file.Close()
	dsn := (&url.URL{Scheme: "file", Path: path}).String() +
		"?_foreign_keys=on&_journal_mode=WAL&_synchronous=FULL&_busy_timeout=5000&_txlock=immediate"
	db, err := sql.Open("sqlite3", dsn)
	if err != nil {
		return nil, err
	}
	db.SetMaxOpenConns(1)
	_, err = db.Exec(`
		CREATE TABLE IF NOT EXISTS account (
			id TEXT PRIMARY KEY, username TEXT UNIQUE NOT NULL, salt BLOB NOT NULL,
			password BLOB NOT NULL, revision INTEGER NOT NULL DEFAULT 0
		);
		CREATE TABLE IF NOT EXISTS session (
			token BLOB PRIMARY KEY, account_id TEXT NOT NULL REFERENCES account(id) ON DELETE CASCADE,
			expires INTEGER NOT NULL
		);
		CREATE INDEX IF NOT EXISTS session_account ON session(account_id);
		CREATE INDEX IF NOT EXISTS session_expires ON session(expires);
		CREATE TABLE IF NOT EXISTS entry (
			account_id TEXT NOT NULL REFERENCES account(id) ON DELETE CASCADE,
			key TEXT NOT NULL, revision INTEGER NOT NULL, value TEXT,
			PRIMARY KEY (account_id, key)
		);
		CREATE INDEX IF NOT EXISTS entry_revision ON entry(account_id, revision);
	`)
	if err != nil {
		db.Close()
		return nil, err
	}
	return db, nil
}
