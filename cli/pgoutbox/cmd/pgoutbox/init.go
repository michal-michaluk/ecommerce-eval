/*
Copyright AppsCode Inc. and Contributors

Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at

    http://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing, software
distributed under the License is distributed on an "AS IS" BASIS,
WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
See the License for the specific language governing permissions and
limitations under the License.
*/

package main

import (
	"context"
	"errors"
	"fmt"
	"log/slog"
	"time"

	"shop/pgoutbox/apis"
	"shop/pgoutbox/internal/listener"
	"shop/pgoutbox/internal/publisher"

	"github.com/jackc/pglogrepl"
	"github.com/jackc/pgx/v5"
	"github.com/jackc/pgx/v5/pgconn"
	"github.com/jackc/pgx/v5/pgproto3"
)

// replicationConn wraps pgconn.PgConn to implement the replication interface expected by the listener.
type replicationConn struct {
	conn *pgconn.PgConn
}

func newReplicationConn(conn *pgconn.PgConn) *replicationConn {
	return &replicationConn{conn: conn}
}

func (r *replicationConn) CreateReplicationSlot(ctx context.Context, slotName, outputPlugin string) (pglogrepl.CreateReplicationSlotResult, error) {
	return pglogrepl.CreateReplicationSlot(ctx, r.conn, slotName, outputPlugin, pglogrepl.CreateReplicationSlotOptions{})
}

func (r *replicationConn) DropReplicationSlot(ctx context.Context, slotName string) error {
	return pglogrepl.DropReplicationSlot(ctx, r.conn, slotName, pglogrepl.DropReplicationSlotOptions{})
}

func (r *replicationConn) StartReplication(ctx context.Context, slotName string, startLsn pglogrepl.LSN, options pglogrepl.StartReplicationOptions) error {
	return pglogrepl.StartReplication(ctx, r.conn, slotName, startLsn, options)
}

func (r *replicationConn) ReceiveMessage(ctx context.Context) ([]byte, error) {
	rawMsg, err := r.conn.ReceiveMessage(ctx)
	if err != nil {
		return nil, err
	}

	if errMsg, ok := rawMsg.(*pgproto3.ErrorResponse); ok {
		return nil, fmt.Errorf("received error from postgres: %s", errMsg.Message)
	}

	msg, ok := rawMsg.(*pgproto3.CopyData)
	if !ok {
		return nil, nil
	}

	return msg.Data, nil
}

func (r *replicationConn) SendStandbyStatusUpdate(ctx context.Context, status pglogrepl.StandbyStatusUpdate) error {
	return pglogrepl.SendStandbyStatusUpdate(ctx, r.conn, status)
}

func (r *replicationConn) IsAlive() bool {
	return !r.conn.IsClosed()
}

func (r *replicationConn) Close() error {
	return r.conn.Close(context.Background())
}

const (
	// connectAttemptTimeout bounds one attempt at establishing the connections:
	// two dials plus the recovery check on the first one.
	connectAttemptTimeout = 10 * time.Second
	// connectRetryInterval is the pause between attempts, so a database that is
	// still starting is waited out instead of failing the process.
	connectRetryInterval = 5 * time.Second
	// connectTimeout is how long the process waits for a database before giving up.
	connectTimeout = 10 * time.Minute
)

// initPgxConnections opens the plain and the replication connection to the
// primary, retrying until connectTimeout.
//
// Both connections are opened directly against PostgreSQL, never through a
// connection pooler: pgpool-II has no support for the logical replication
// protocol — it implements neither the `replication=database` startup option nor
// the CopyBoth mode that START_REPLICATION switches the connection into — so a
// stream routed through it stalls and is torn down.
func initPgxConnections(ctx context.Context, dsn string, logger *slog.Logger) (*pgx.Conn, *pgconn.PgConn, error) {
	ctx, cancel := context.WithTimeout(ctx, connectTimeout)
	defer cancel()

	for {
		pgConn, pgReplConn, err := connect(ctx, dsn, logger)
		if err == nil {
			return pgConn, pgReplConn, nil
		}

		logger.Error("db connection", slog.String("error", err.Error()))

		select {
		case <-ctx.Done():
			return nil, nil, fmt.Errorf("wait for db connection: %w", err)
		case <-time.After(connectRetryInterval):
		}
	}
}

func connect(ctx context.Context, dsn string, logger *slog.Logger) (*pgx.Conn, *pgconn.PgConn, error) {
	// pgx sets no dial timeout of its own, so without a per attempt deadline a
	// single unreachable address blocks on the kernel's SYN retries and eats most
	// of the overall budget, and the retry interval never gets to apply. The
	// deadline is safe to release once connected: pgconn stops watching the
	// context when Connect returns.
	ctx, cancel := context.WithTimeout(ctx, connectAttemptTimeout)
	defer cancel()

	pgConn, err := pgx.Connect(ctx, dsn)
	if err != nil {
		return nil, nil, fmt.Errorf("db connection: %w", err)
	}

	// Ask the node itself rather than trusting the address it was reached by: a
	// plain PostgreSQL host may be a standby, and a standby is a wait-and-retry,
	// not a hard failure.
	if err = verifyNotInRecovery(ctx, pgConn); err != nil {
		closeConn(ctx, pgConn, logger)

		return nil, nil, err
	}

	replCfg, err := pgconn.ParseConfig(dsn)
	if err != nil {
		closeConn(ctx, pgConn, logger)

		return nil, nil, fmt.Errorf("parse dsn for replication: %w", err)
	}

	replCfg.RuntimeParams["replication"] = "database"

	pgReplConn, err := pgconn.ConnectConfig(ctx, replCfg)
	if err != nil {
		closeConn(ctx, pgConn, logger)

		return nil, nil, fmt.Errorf("db replication connection: %w", err)
	}

	return pgConn, pgReplConn, nil
}

// errInRecovery reports a connection that landed on a standby. Slots and the
// replication stream all require the primary.
var errInRecovery = errors.New("node is in recovery, it is a standby and not the primary")

// verifyNotInRecovery fails when the connected node is a standby.
func verifyNotInRecovery(ctx context.Context, conn *pgx.Conn) error {
	inRecovery, err := listener.NewRepository(conn).IsInRecovery(ctx)
	if err != nil {
		return fmt.Errorf("query recovery state: %w", err)
	}

	if inRecovery {
		return errInRecovery
	}

	return nil
}

func closeConn(ctx context.Context, conn *pgx.Conn, logger *slog.Logger) {
	if err := conn.Close(ctx); err != nil {
		logger.Warn("close db connection", "err", err)
	}
}

// factoryPublisher represents a factory function for creating a publisher.
func factoryPublisher(cfg apis.PublisherCfg) (publisher.Publisher, error) {
	switch cfg.Type {
	case apis.PublisherTypeKafka:
		pub, err := publisher.NewKafka(cfg.Kafka, cfg.Address)
		if err != nil {
			return nil, fmt.Errorf("kafka publisher: %w", err)
		}

		return pub, nil
	case apis.PublisherTypeNats:
		pub, err := publisher.NewNats(cfg.NATS, cfg.Address)
		if err != nil {
			return nil, fmt.Errorf("nats publisher: %w", err)
		}

		return pub, nil
	case apis.PublisherTypeRabbitMQ:
		pub, err := publisher.NewRabbit(cfg.RabbitMQ, cfg.Address)
		if err != nil {
			return nil, fmt.Errorf("rabbitmq publisher: %w", err)
		}

		return pub, nil
	default:
		return nil, fmt.Errorf("unknown publisher type: %s", cfg.Type)
	}
}
