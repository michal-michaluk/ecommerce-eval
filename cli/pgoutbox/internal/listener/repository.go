package listener

import (
	"context"
	"errors"
	"fmt"

	"github.com/jackc/pgx/v5"
)

// conn is the part of *pgx.Conn the repository uses, so the preflight can be
// tested against scripted answers instead of a database.
type conn interface {
	QueryRow(ctx context.Context, sql string, args ...any) pgx.Row
	IsClosed() bool
	Close(ctx context.Context) error
}

// RepositoryImpl service repository.
type RepositoryImpl struct {
	conn conn
}

// NewRepository returns a new instance of the repository.
func NewRepository(conn *pgx.Conn) *RepositoryImpl {
	return &RepositoryImpl{conn: conn}
}

// ErrSlotNotReady reports a slot that exists but has no restart LSN yet. A slot
// synchronized from a primary by sync_replication_slots looks like this until the
// first sync completes, which is exactly the state a just promoted standby can be
// found in. There is nothing to resume from and nothing to create, so the caller
// has to wait rather than treat it as either.
var ErrSlotNotReady = errors.New("replication slot has no restart lsn yet")

// Preflight proves the database can carry the outbox stream before anything is
// started: a logical WAL level, a publication that exists, the outbox table, and
// a publication that actually covers it. Each failure names what to fix, because
// every one of them otherwise looks the same from the outside: a listener that
// runs and publishes nothing.
//
// It returns the table as PostgreSQL resolved it, schema-qualified, which is what
// the row filter then matches — the config may name the table without a schema,
// but exactly one relation is meant.
func (r RepositoryImpl) Preflight(ctx context.Context, publication, table string) (string, error) {
	var walLevel string

	if err := r.conn.QueryRow(ctx, "SHOW wal_level;").Scan(&walLevel); err != nil {
		return "", fmt.Errorf("read wal_level: %w", err)
	}

	if walLevel != "logical" {
		return "", fmt.Errorf("wal_level is %q, not \"logical\": a replication slot cannot be created", walLevel)
	}

	var publications int
	if err := r.conn.QueryRow(ctx, "SELECT count(*) FROM pg_publication WHERE pubname = $1;", publication).
		Scan(&publications); err != nil {
		return "", fmt.Errorf("look up publication %q: %w", publication, err)
	}

	if publications == 0 {
		return "", fmt.Errorf("publication %q does not exist", publication)
	}

	// Resolved by PostgreSQL rather than by splitting the configured name:
	// to_regclass honours search_path and quoting, so a bare `outbox` and an
	// explicit `public.outbox` both land on the one relation that exists.
	var schema, name string

	const relationSQL = `SELECT n.nspname, c.relname FROM pg_class c
		JOIN pg_namespace n ON n.oid = c.relnamespace
		WHERE c.oid = to_regclass($1);`

	err := r.conn.QueryRow(ctx, relationSQL, table).Scan(&schema, &name)
	if errors.Is(err, pgx.ErrNoRows) {
		return "", fmt.Errorf("table %q does not exist", table)
	}

	if err != nil {
		return "", fmt.Errorf("look up table %q: %w", table, err)
	}

	var covered bool

	const coveredSQL = `SELECT EXISTS (
		SELECT 1 FROM pg_publication_tables
		WHERE pubname = $1 AND schemaname = $2 AND tablename = $3
	);`

	if err := r.conn.QueryRow(ctx, coveredSQL, publication, schema, name).Scan(&covered); err != nil {
		return "", fmt.Errorf("look up tables published by %q: %w", publication, err)
	}

	if !covered {
		return "", fmt.Errorf("publication %q does not publish table %q", publication, schema+"."+name)
	}

	return schema + "." + name, nil
}

// GetSlotLSN returns the value of the last offset for a specific slot. It
// returns an empty string when the slot does not exist.
func (r RepositoryImpl) GetSlotLSN(ctx context.Context, slotName string) (string, error) {
	var (
		lsnIsNull     bool
		restartLSNStr string
	)

	// restart_lsn is nullable, so it is tested and defaulted in SQL: scanning a
	// NULL into a string fails, which would turn a recoverable wait into a
	// startup error about the wrong thing.
	err := r.conn.QueryRow(ctx,
		"SELECT restart_lsn IS NULL, coalesce(restart_lsn::text, '') FROM pg_replication_slots WHERE slot_name=$1;",
		slotName).Scan(&lsnIsNull, &restartLSNStr)

	if errors.Is(err, pgx.ErrNoRows) {
		return "", nil
	}

	if err != nil {
		return "", err
	}

	if lsnIsNull {
		return "", ErrSlotNotReady
	}

	return restartLSNStr, nil
}

// IsAlive check database connection problems.
func (r RepositoryImpl) IsAlive() bool {
	return !r.conn.IsClosed()
}

// IsInRecovery reports whether the connected node is a standby. A node that was
// demoted by a failover answers true, and it has no WAL to stream. The query
// doubles as an active connection check: an open but dead socket makes it fail
// or time out, which IsAlive cannot see.
func (r RepositoryImpl) IsInRecovery(ctx context.Context) (bool, error) {
	var inRecovery bool

	if err := r.conn.QueryRow(ctx, "SELECT pg_is_in_recovery();").Scan(&inRecovery); err != nil {
		return false, fmt.Errorf("query recovery state: %w", err)
	}

	return inRecovery, nil
}

// Close database connection.
func (r RepositoryImpl) Close(ctx context.Context) error {
	return r.conn.Close(ctx)
}

// IsReplicationActive returns true if the replication slot is already active, false otherwise.
func (r RepositoryImpl) IsReplicationActive(ctx context.Context, slotName string) (bool, error) {
	var activePID int

	err := r.conn.QueryRow(ctx, "SELECT active_pid FROM pg_replication_slots WHERE slot_name=$1 AND active=true;", slotName).
		Scan(&activePID)

	if errors.Is(err, pgx.ErrNoRows) {
		return false, nil
	}

	return true, err
}
