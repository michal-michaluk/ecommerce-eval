package listener

import (
	"context"
	"errors"
	"fmt"
	"log/slog"
	"os"
	"os/signal"
	"sync"
	"time"

	"shop/pgoutbox/apis"
	tx "shop/pgoutbox/internal/listener/transaction"

	"github.com/jackc/pglogrepl"
	"golang.org/x/sync/errgroup"
)

// Logical decoding plugin.
const pgOutputPlugin = "pgoutput"

const (
	// refreshConnection is how often both connections and the recovery state are
	// checked, so a failover is noticed instead of waiting on a silent stream.
	refreshConnection = 10 * time.Second
	// heartbeatInterval is how often a standby status update is sent, which is
	// what PostgreSQL reads as "this replica is still alive".
	heartbeatInterval = 10 * time.Second
)

type eventPublisher interface {
	Publish(ctx context.Context, msg apis.Event) error
}

type parser interface {
	ParseWalMessage([]byte, *tx.WAL) error
}

type replication interface {
	CreateReplicationSlot(ctx context.Context, slotName, outputPlugin string) (pglogrepl.CreateReplicationSlotResult, error)
	DropReplicationSlot(ctx context.Context, slotName string) error
	StartReplication(ctx context.Context, slotName string, startLsn pglogrepl.LSN, options pglogrepl.StartReplicationOptions) error
	ReceiveMessage(ctx context.Context) ([]byte, error)
	SendStandbyStatusUpdate(ctx context.Context, status pglogrepl.StandbyStatusUpdate) error
	IsAlive() bool
	Close() error
}

type repository interface {
	Preflight(ctx context.Context, publication, table string) (string, error)
	GetSlotLSN(ctx context.Context, slotName string) (string, error)
	IsReplicationActive(ctx context.Context, slotName string) (bool, error)
	IsInRecovery(ctx context.Context) (bool, error)
	IsAlive() bool
	Close(ctx context.Context) error
}

// Listener main service struct.
type Listener struct {
	cfg *apis.Config
	log *slog.Logger
	mu  sync.RWMutex
	// sendMu serializes writes to the replication connection. Standby status
	// updates are sent from both the stream goroutine, on ack and on a requested
	// reply, and the heartbeat goroutine. pglogrepl writes them straight to the
	// connection's frontend without taking pgconn's lock, so two concurrent
	// senders race on the write buffer and can interleave two CopyData frames
	// into one malformed message.
	sendMu     sync.Mutex
	publisher  eventPublisher
	replicator replication
	repository repository
	parser     parser
	lsn        pglogrepl.LSN
}

var (
	errReplConnectionIsLost = errors.New("replication connection to postgres is lost")
	errConnectionIsLost     = errors.New("db connection to postgres is lost")
	errReplDidNotStart      = errors.New("replication did not start")
	errPrimaryDemoted       = errors.New("postgres node is in recovery, it is no longer the primary")
)

// NewWalListener create and initialize new service instance.
func NewWalListener(
	cfg *apis.Config,
	log *slog.Logger,
	repo repository,
	repl replication,
	pub eventPublisher,
	parser parser,
) *Listener {
	return &Listener{
		log:        log,
		cfg:        cfg,
		publisher:  pub,
		repository: repo,
		replicator: repl,
		parser:     parser,
	}
}

// Process is the main service entry point.
func (l *Listener) Process(ctx context.Context) error {
	logger := l.log.With("slot_name", l.cfg.Listener.Slot)

	ctx, stop := signal.NotifyContext(ctx, os.Interrupt)
	defer stop()

	logger.Info("service was started")

	// Nothing is streamed before the cluster is proved ready: a wrong wal_level,
	// a publication that does not exist or a table the publication does not cover
	// all end in the same silent behaviour — a listener that runs and publishes
	// nothing.
	//
	// The table comes back as PostgreSQL resolved it, schema-qualified, so the
	// coverage check and the row filter are about the same relation even when the
	// config names it without a schema.
	relation, err := l.repository.Preflight(ctx, l.cfg.Listener.Publication, l.cfg.Listener.Table)
	if err != nil {
		return fmt.Errorf("preflight: %w", err)
	}

	slotIsExists, err := l.slotIsExists(ctx)
	if err != nil {
		return fmt.Errorf("slot is exists: %w", err)
	}

	if !slotIsExists {
		lsn, err := l.createSlot(ctx)
		if err != nil {
			return err
		}

		l.setLSN(lsn)

		logger.Info("new slot was created", slog.String("slot", l.cfg.Listener.Slot))
	} else {
		logger.Info("slot already exists, LSN updated")
	}

	if replicationActive, err := l.repository.IsReplicationActive(ctx, l.cfg.Listener.Slot); err != nil || replicationActive {
		l.log.Error(
			"replication seems to already be alive or unable to check it",
			slog.String("slot", l.cfg.Listener.Slot),
		)

		return errReplDidNotStart
	}

	// WithContext so that whichever goroutine fails first cancels the other.
	// Otherwise a lost connection detected by checkConnection would never reach
	// Wait, because Stream stays blocked in ReceiveMessage.
	group, ctx := errgroup.WithContext(ctx)

	group.Go(func() error {
		return l.Stream(ctx, relation)
	})
	group.Go(func() error {
		return l.checkConnection(ctx)
	})

	err = group.Wait()

	// Closed only once both goroutines have returned. Closing earlier races with
	// the stream and heartbeat writes still in flight on the same connection.
	if stopErr := l.Stop(); stopErr != nil {
		logger.Error("failed to stop service", "err", stopErr)
	}

	if err != nil {
		return fmt.Errorf("group: %w", err)
	}

	return nil
}

const (
	// recoveryCheckTimeout bounds the recovery state query so that an open but
	// dead socket surfaces as a failure instead of blocking the check forever.
	recoveryCheckTimeout = 5 * time.Second
	// maxRecoveryCheckFailures is how many consecutive failed recovery checks are
	// tolerated, so that a transient error does not restart the service. Note
	// this only absorbs errors the server answers with: a check that hits
	// recoveryCheckTimeout makes pgx close the connection, so the IsAlive check
	// on the next tick fails regardless of the count.
	maxRecoveryCheckFailures = 3
)

// checkConnection periodically checks connections.
func (l *Listener) checkConnection(ctx context.Context) error {
	refresh := time.NewTicker(refreshConnection)
	defer refresh.Stop()

	var recoveryCheckFailures int

	for {
		select {
		case <-refresh.C:
			if !l.replicator.IsAlive() {
				return fmt.Errorf("replicator: %w", errReplConnectionIsLost)
			}

			if !l.repository.IsAlive() {
				return fmt.Errorf("repository: %w", errConnectionIsLost)
			}

			// IsAlive only reports a connection PostgreSQL closed on us. A node
			// demoted by a failover, or one behind a black holed network path,
			// keeps the socket open while sending no WAL, so ask it explicitly.
			inRecovery, err := l.isInRecovery(ctx)
			if err != nil {
				recoveryCheckFailures++

				l.log.Warn(
					"recovery state check failed",
					slog.Int("failures", recoveryCheckFailures),
					"err", err,
				)

				if recoveryCheckFailures >= maxRecoveryCheckFailures {
					return fmt.Errorf("repository: %w: %w", errConnectionIsLost, err)
				}

				continue
			}

			recoveryCheckFailures = 0

			if inRecovery {
				return errPrimaryDemoted
			}
		case <-ctx.Done():
			l.log.Debug("check connection: context was canceled")
			return nil
		}
	}
}

func (l *Listener) isInRecovery(ctx context.Context) (bool, error) {
	ctx, cancel := context.WithTimeout(ctx, recoveryCheckTimeout)
	defer cancel()

	return l.repository.IsInRecovery(ctx)
}

// createSlot creates the logical replication slot and returns its consistent
// point LSN.
func (l *Listener) createSlot(ctx context.Context) (pglogrepl.LSN, error) {
	result, err := l.replicator.CreateReplicationSlot(ctx, l.cfg.Listener.Slot, pgOutputPlugin)
	if err != nil {
		return 0, fmt.Errorf("create replication slot: %w", err)
	}

	return pglogrepl.ParseLSN(result.ConsistentPoint)
}

// slotIsExists checks whether a slot has already been created and if it has been created uses it.
func (l *Listener) slotIsExists(ctx context.Context) (bool, error) {
	restartLSNStr, err := l.repository.GetSlotLSN(ctx, l.cfg.Listener.Slot)
	if err != nil {
		return false, fmt.Errorf("get slot lsn: %w", err)
	}

	if len(restartLSNStr) == 0 {
		l.log.Warn("restart LSN not found", slog.String("slot_name", l.cfg.Listener.Slot))
		return false, nil
	}

	lsn, err := pglogrepl.ParseLSN(restartLSNStr)
	if err != nil {
		return false, fmt.Errorf("parse lsn: %w", err)
	}

	l.setLSN(lsn)

	return true, nil
}

const protoVersion = "proto_version '1'"

// Stream receives event from PostgreSQL.
// Accept message, keep the inserts into the outbox table and publish them.
func (l *Listener) Stream(ctx context.Context, relation string) error {
	pluginArgs := []string{protoVersion, publicationNames(l.cfg.Listener.Publication)}

	if err := l.replicator.StartReplication(
		ctx,
		l.cfg.Listener.Slot,
		l.readLSN(),
		pglogrepl.StartReplicationOptions{PluginArgs: pluginArgs},
	); err != nil {
		return fmt.Errorf("start replication: %w", err)
	}

	// The heartbeat shares the replication connection, so it must be gone before
	// Stream returns: the caller closes that connection once Stream is done.
	heartbeatCtx, stopHeartbeat := context.WithCancel(ctx)
	heartbeatDone := make(chan struct{})

	go func() {
		defer close(heartbeatDone)
		l.SendPeriodicHeartbeats(heartbeatCtx)
	}()

	defer func() {
		stopHeartbeat()
		<-heartbeatDone
	}()

	txWAL := tx.NewWAL(l.log)

	for {
		if err := ctx.Err(); err != nil {
			l.log.Warn("stream: context canceled", "err", err)
			return nil
		}

		rawMsg, err := l.replicator.ReceiveMessage(ctx)
		if err != nil {
			// A cancelled context is a shutdown, not a failure. pgconn aborts the
			// blocked read by setting a deadline, so the error surfaces here as an
			// I/O timeout rather than as context.Canceled.
			if ctx.Err() != nil {
				l.log.Warn("stream: context canceled", "err", err)
				return nil
			}

			return fmt.Errorf("receive message: %w", err)
		}

		if rawMsg == nil {
			l.log.Debug("got empty message")
			continue
		}

		if err = l.processRawMessage(ctx, rawMsg, txWAL, relation); err != nil {
			return fmt.Errorf("process message: %w", err)
		}
	}
}

func (l *Listener) processRawMessage(ctx context.Context, rawMsg []byte, txWAL *tx.WAL, relation string) error {
	if len(rawMsg) == 0 {
		l.log.Debug("empty raw message")
		return nil
	}

	msgType := rawMsg[0]

	switch msgType {
	case pglogrepl.XLogDataByteID:
		xld, err := pglogrepl.ParseXLogData(rawMsg[1:])
		if err != nil {
			return fmt.Errorf("parse xlog data: %w", err)
		}

		l.log.Debug("WAL message has been received", slog.String("wal", xld.WALStart.String()))

		if err := l.parser.ParseWalMessage(xld.WALData, txWAL); err != nil {
			return fmt.Errorf("parse: %w", err)
		}

		if txWAL.CommitTime != nil {
			messages, rejected := txWAL.Events(relation)

			for _, rejection := range rejected {
				l.log.Error("outbox row rejected", "err", rejection)
			}

			if err := l.publish(ctx, messages); err != nil {
				return err
			}

			txWAL.Clear()

			// Acknowledged only here: at the transaction boundary, and only once the
			// broker has taken every message of it. confirmed_flush_lsn therefore
			// never runs past a transaction that was not published, so a restart is
			// asked for that transaction again instead of skipping the row.
			if xld.WALStart > l.readLSN() {
				if err := l.AckWalMessage(ctx, xld.WALStart); err != nil {
					return fmt.Errorf("ack: %w", err)
				}

				l.log.Debug("ack WAL message", slog.String("lsn", l.readLSN().String()))
			}
		}

	case pglogrepl.PrimaryKeepaliveMessageByteID:
		pkm, err := pglogrepl.ParsePrimaryKeepaliveMessage(rawMsg[1:])
		if err != nil {
			return fmt.Errorf("parse primary keepalive: %w", err)
		}

		l.log.Debug(
			"received server heartbeat",
			slog.String("server_wal_end", pkm.ServerWALEnd.String()),
			slog.Time("server_time", pkm.ServerTime),
		)

		// ServerWALEnd is deliberately not adopted into the stored LSN. It is the end
		// of the WAL on the server, ahead of what was published here, and this LSN is
		// what the heartbeat acknowledges: adopting it would confirm rows that were
		// never sent to the broker.
		if pkm.ReplyRequested {
			l.log.Debug("status requested")

			if err := l.SendStandbyStatus(ctx); err != nil {
				l.log.Warn("send standby status", "err", err)
			}
		}
	}

	return nil
}

// publish sends one message per outbox row. It stops at the first failure, which
// stops the stream before the transaction is acknowledged, so PostgreSQL replays
// it on the next start instead of losing the rows behind the failure. A row is
// handed over as it stands: this is not where an empty or NULL payload is
// judged.
func (l *Listener) publish(ctx context.Context, messages []apis.Event) error {
	for _, message := range messages {
		if err := l.publisher.Publish(ctx, message); err != nil {
			return fmt.Errorf("publish %q: %w", message.Topic, err)
		}

		l.log.Info(
			"outbox row published",
			slog.String("topic", message.Topic),
			slog.String("key", string(message.Key)),
			slog.Int("bytes", len(message.Value)),
			slog.Bool("null_payload", message.NullPayload),
			slog.String("lsn", l.readLSN().String()),
		)
	}

	return nil
}

func publicationNames(publication string) string {
	return fmt.Sprintf(`publication_names '%s'`, publication)
}

// Stop is a finalizer function.
func (l *Listener) Stop() error {
	if err := l.repository.Close(context.Background()); err != nil {
		return fmt.Errorf("repository close: %w", err)
	}

	if err := l.replicator.Close(); err != nil {
		return fmt.Errorf("replicator close: %w", err)
	}

	l.log.Info("service was stopped")

	return nil
}

// SendPeriodicHeartbeats send periodic keep living heartbeats to the server.
func (l *Listener) SendPeriodicHeartbeats(ctx context.Context) {
	heart := time.NewTicker(heartbeatInterval)
	defer heart.Stop()

	for {
		select {
		case <-ctx.Done():
			l.log.Warn("periodic heartbeats: context was canceled")
			return
		case <-heart.C:
			if err := l.SendStandbyStatus(ctx); err != nil {
				l.log.Error("failed to send heartbeat status", "err", err)

				continue
			}

			l.log.Debug("sending periodic heartbeat status")
		}
	}
}

// SendStandbyStatus sends a StandbyStatusUpdate with the current RestartLSN value to the server.
func (l *Listener) SendStandbyStatus(ctx context.Context) error {
	l.sendMu.Lock()
	defer l.sendMu.Unlock()

	status := pglogrepl.StandbyStatusUpdate{
		WALWritePosition: l.readLSN(),
	}

	if err := l.replicator.SendStandbyStatusUpdate(ctx, status); err != nil {
		return fmt.Errorf("unable to send StandbyStatusUpdate: %w", err)
	}

	return nil
}

// AckWalMessage acknowledge received wal message.
func (l *Listener) AckWalMessage(ctx context.Context, lsn pglogrepl.LSN) error {
	l.setLSN(lsn)

	if err := l.SendStandbyStatus(ctx); err != nil {
		return fmt.Errorf("send status: %w", err)
	}

	return nil
}

func (l *Listener) readLSN() pglogrepl.LSN {
	l.mu.RLock()
	defer l.mu.RUnlock()

	return l.lsn
}

func (l *Listener) setLSN(lsn pglogrepl.LSN) {
	l.mu.Lock()
	defer l.mu.Unlock()

	l.lsn = lsn
}
