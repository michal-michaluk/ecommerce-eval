// Command outbox-relay publishes a service's transactional outbox rows to
// Kafka. It is the sidecar proven against shop-k3s: github.com/shani8615/go-outbox
// polls the table the service writes in its business transaction, and this
// process is the only Kafka producer for it. Exactly one replica per service.
package main

import (
	"context"
	"database/sql"
	"errors"
	"flag"
	"fmt"
	"log/slog"
	"os"
	"os/signal"
	"syscall"
	"time"

	_ "github.com/lib/pq"
	"github.com/shani8615/go-outbox"
)

const defaultConfig = "/etc/outbox-relay/config.yaml"

func main() {
	if err := run(); err != nil {
		slog.Error("relay exited", slog.String("error", err.Error()))
		os.Exit(1)
	}
}

// run dispatches on argv, falling back to SUBCOMMAND: some kubectl invocations
// silently drop the positional argument (proven in the spike).
func run() error {
	args := os.Args[1:]
	cmd := envOr("SUBCOMMAND", "serve")
	if len(args) > 0 {
		cmd, args = args[0], args[1:]
	}
	fs := flag.NewFlagSet(cmd, flag.ExitOnError)
	path := fs.String("config", envOr("CONFIG", defaultConfig), "relay config file")
	if err := fs.Parse(args); err != nil {
		return err
	}
	cfg, err := loadConfig(*path)
	if err != nil {
		return err
	}
	switch cmd {
	case "serve":
		return serve(cfg)
	case "topics":
		return ensureTopics(cfg)
	case "probe":
		return probeTopics(cfg)
	case "consume":
		return consumeTopics(cfg)
	case "state":
		return printState(cfg)
	}
	return fmt.Errorf("unknown command %q", cmd)
}

// serve declares the topics, then relays batches until SIGTERM. The outbox table
// must already exist: DDL belongs to the service's migration, never to the relay.
func serve(cfg config) error {
	db, err := openDB(cfg)
	if err != nil {
		return err
	}
	defer db.Close()
	exists, err := tableExists(db, cfg.Table)
	if err != nil {
		return err
	}
	if !exists {
		return fmt.Errorf("table %q does not exist: the service's own migration has not run", cfg.Table)
	}
	if err := ensureTopics(cfg); err != nil {
		return err
	}

	store, err := outbox.NewPostgres(db, cfg.Table)
	if err != nil {
		return err
	}
	pub, err := newPublisher(cfg.Brokers)
	if err != nil {
		return err
	}
	defer pub.close()

	relay := outbox.NewRelay(store, pub)
	relay.BatchSize = cfg.Batch
	relay.Interval = time.Duration(cfg.Interval)
	relay.StopOnError = true

	ctx, stop := signal.NotifyContext(context.Background(), syscall.SIGINT, syscall.SIGTERM)
	defer stop()
	slog.Info("relay-start", slog.Any("topics", topicNames(cfg)), slog.String("table", cfg.Table),
		slog.Int("batch", cfg.Batch), slog.Duration("interval", relay.Interval))
	if err := relay.Run(ctx); err != nil && !errors.Is(err, context.Canceled) {
		return err
	}
	slog.Info("relay-stopped")
	return nil
}

func openDB(cfg config) (*sql.DB, error) {
	dsn, err := cfg.postgresDSN()
	if err != nil {
		return nil, err
	}
	db, err := sql.Open("postgres", dsn)
	if err != nil {
		return nil, err
	}
	db.SetMaxOpenConns(4)
	if err := db.PingContext(context.Background()); err != nil {
		db.Close()
		return nil, fmt.Errorf("ping postgres: %w", err)
	}
	return db, nil
}

func tableExists(db *sql.DB, table string) (bool, error) {
	var name *string
	if err := db.QueryRowContext(context.Background(), `SELECT to_regclass($1)::text`, table).Scan(&name); err != nil {
		return false, fmt.Errorf("look up table %s: %w", table, err)
	}
	return name != nil, nil
}

// printState dumps the outbox rows, untruncated, so a stuck row is quotable.
func printState(cfg config) error {
	db, err := openDB(cfg)
	if err != nil {
		return err
	}
	defer db.Close()
	if _, err := outbox.NewPostgres(db, cfg.Table); err != nil { // rejects an unsafe table name
		return err
	}
	q := fmt.Sprintf(`SELECT id, topic, msg_key, published_at IS NOT NULL, attempts,
        coalesce(last_error,''), convert_from(payload,'UTF8')
        FROM %s ORDER BY id`, cfg.Table)
	rows, err := db.QueryContext(context.Background(), q)
	if err != nil {
		return err
	}
	defer rows.Close()
	fmt.Println("id | topic | key | published | attempts | last_error | payload")
	for rows.Next() {
		var id int64
		var topic, key, lastErr, payload string
		var published bool
		var attempts int
		if err := rows.Scan(&id, &topic, &key, &published, &attempts, &lastErr, &payload); err != nil {
			return err
		}
		fmt.Printf("%d | %s | %s | %v | %d | %q | %s\n", id, topic, key, published, attempts, lastErr, payload)
	}
	return rows.Err()
}

func topicNames(cfg config) []string {
	names := make([]string, len(cfg.Topics))
	for i, t := range cfg.Topics {
		names[i] = t.Name
	}
	return names
}
