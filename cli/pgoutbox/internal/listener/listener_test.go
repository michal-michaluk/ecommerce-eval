package listener

import (
	"context"
	"errors"
	"io"
	"log/slog"
	"testing"
	"time"

	"shop/pgoutbox/apis"
	"shop/pgoutbox/internal/listener/transaction"
	"shop/pgoutbox/internal/pgtest"

	"github.com/jackc/pglogrepl"
	"github.com/stretchr/testify/assert"
	"github.com/stretchr/testify/require"
)

// fakePublisher stands in for the broker: it records what the listener hands to
// a real publisher, so the test proves the message and not the transport.
type fakePublisher struct {
	published []apis.Event
	err       error
}

func (f *fakePublisher) Publish(_ context.Context, msg apis.Event) error {
	if f.err != nil {
		return f.err
	}

	f.published = append(f.published, msg)

	return nil
}

// fakeReplication stands in for the replication connection; only the standby
// status updates are recorded, they are what proves the LSN handling.
type fakeReplication struct {
	statuses []pglogrepl.StandbyStatusUpdate
}

func (f *fakeReplication) CreateReplicationSlot(context.Context, string, string) (pglogrepl.CreateReplicationSlotResult, error) {
	return pglogrepl.CreateReplicationSlotResult{}, nil
}

func (f *fakeReplication) DropReplicationSlot(context.Context, string) error { return nil }

func (f *fakeReplication) StartReplication(context.Context, string, pglogrepl.LSN, pglogrepl.StartReplicationOptions) error {
	return nil
}

func (f *fakeReplication) ReceiveMessage(context.Context) ([]byte, error) { return nil, nil }

func (f *fakeReplication) SendStandbyStatusUpdate(_ context.Context, status pglogrepl.StandbyStatusUpdate) error {
	f.statuses = append(f.statuses, status)

	return nil
}

func (f *fakeReplication) IsAlive() bool { return true }

func (f *fakeReplication) Close() error { return nil }

func newTestListener(pub eventPublisher) (*Listener, *fakeReplication) {
	replication := &fakeReplication{}

	logger := slog.New(slog.NewJSONHandler(io.Discard, nil))

	cfg := &apis.Config{
		Listener: apis.ListenerCfg{Slot: "pgoutbox", Publication: "pgoutbox", Table: "outbox"},
	}

	return &Listener{
		cfg:        cfg,
		log:        logger,
		publisher:  pub,
		replicator: replication,
		parser:     transaction.NewParser(logger),
	}, replication
}

// outboxColumns is the table the services write in their business transaction.
func outboxColumns() []pgtest.Column {
	return []pgtest.Column{
		{Name: "id", DataType: transaction.Int8OID, TypeMod: -1, Key: true},
		{Name: "topic", DataType: transaction.TextOID, TypeMod: -1},
		{Name: "msg_key", DataType: transaction.TextOID, TypeMod: -1},
		{Name: "payload", DataType: transaction.ByteaOID, TypeMod: -1},
		{Name: "headers", DataType: transaction.JSONBOID, TypeMod: -1},
		{Name: "created_at", DataType: transaction.TimestamptzOID, TypeMod: -1},
		{Name: "published_at", DataType: transaction.TimestamptzOID, TypeMod: -1},
		{Name: "attempts", DataType: transaction.Int4OID, TypeMod: -1},
		{Name: "last_error", DataType: transaction.TextOID, TypeMod: -1},
	}
}

// outboxValues is one row as pgoutput sends it: everything text, the payload as
// the hex literal PostgreSQL produces for bytea.
func outboxValues(topic, key string, payload []byte) [][]byte {
	return [][]byte{
		[]byte("1"),
		[]byte(topic),
		[]byte(key),
		payload,
		nil,
		[]byte("2024-01-15 10:30:00+00"),
		nil,
		[]byte("0"),
		nil,
	}
}

func commitTime() time.Time {
	return time.Date(2024, 1, 15, 10, 30, 0, 0, time.UTC)
}

// replay feeds the pgoutput messages of one transaction through the listener the
// way the stream does: one XLogData frame each, ending with the commit. It
// returns the LSN of the last frame, which is the transaction end the listener
// has to acknowledge.
func replay(t *testing.T, l *Listener, walData ...[]byte) (pglogrepl.LSN, error) {
	t.Helper()

	const lsnStep = 0x10

	wal := transaction.NewWAL(l.log)
	lsn := pglogrepl.LSN(0x100)

	for _, data := range walData {
		lsn += lsnStep

		frame := pgtest.XLogData(lsn, lsn+lsnStep, time.Now(), data)
		if err := l.processRawMessage(context.Background(), frame, wal, relation); err != nil {
			return lsn, err
		}
	}

	return lsn, nil
}

func outboxTransaction() [][]byte {
	return outboxTransactionIn("public")
}

func outboxTransactionIn(schema string) [][]byte {
	return [][]byte{
		pgtest.Begin(pglogrepl.LSN(0x100), commitTime(), 1),
		pgtest.Relation(pgtest.RelationID, schema, "outbox", outboxColumns()),
	}
}

// relation is what the preflight resolves from listener.table.
const relation = "public.outbox"

func TestProcessRawMessagePublishesOutboxRow(t *testing.T) {
	pub := &fakePublisher{}
	l, replication := newTestListener(pub)

	walData := append(outboxTransaction(),
		pgtest.Insert(pgtest.RelationID, outboxValues("basket", "B-1", []byte(`\x7b2261223a317d`))),
		pgtest.Commit(pglogrepl.LSN(0x100), pglogrepl.LSN(0x180), commitTime()),
	)

	end, err := replay(t, l, walData...)
	require.NoError(t, err)

	require.Len(t, pub.published, 1)
	assert.Equal(t, "basket", pub.published[0].Topic)
	assert.Equal(t, []byte("B-1"), pub.published[0].Key)
	assert.Equal(t, []byte(`{"a":1}`), pub.published[0].Value)

	// Exactly one acknowledgement, on the commit frame and after the publish.
	require.Len(t, replication.statuses, 1)
	assert.Equal(t, end, replication.statuses[0].WALWritePosition)
	assert.Equal(t, end, l.readLSN())
}

// TestProcessRawMessagePassesPayloadStates proves the listener is neutral about
// the payload: the three states reach the publisher apart, so a NULL payload is
// still recognisable as a delete once it gets to Kafka.
func TestProcessRawMessagePassesPayloadStates(t *testing.T) {
	pub := &fakePublisher{}
	l, _ := newTestListener(pub)

	walData := append(outboxTransaction(),
		pgtest.Insert(pgtest.RelationID, outboxValues("fulfillment-process", "OP-1", []byte(`\x7b22706f63223a747275657d`))),
		pgtest.Insert(pgtest.RelationID, outboxValues("fulfillment-process", "OP-2", []byte(`\x`))),
		pgtest.Insert(pgtest.RelationID, outboxValues("fulfillment-process", "OP-3", nil)),
		pgtest.Commit(pglogrepl.LSN(0x100), pglogrepl.LSN(0x180), commitTime()),
	)

	_, err := replay(t, l, walData...)
	require.NoError(t, err)

	require.Len(t, pub.published, 3)

	assert.Equal(t, []byte(`{"poc":true}`), pub.published[0].Value)
	assert.False(t, pub.published[0].NullPayload)

	assert.NotNil(t, pub.published[1].Value, "an empty payload is a value, not a delete")
	assert.Empty(t, pub.published[1].Value)
	assert.False(t, pub.published[1].NullPayload)

	assert.True(t, pub.published[2].NullPayload, "a NULL payload has to stay a delete")
	assert.Nil(t, pub.published[2].Value)
	assert.Equal(t, []byte("OP-3"), pub.published[2].Key, "a tombstone needs its key")
}

// TestProcessRawMessageIgnoresOtherSchema proves the table filter is the relation
// the preflight resolved, not a bare table name: an outbox table in another
// schema is not this outbox.
func TestProcessRawMessageIgnoresOtherSchema(t *testing.T) {
	pub := &fakePublisher{}
	l, _ := newTestListener(pub)

	walData := append(outboxTransactionIn("reporting"),
		pgtest.Insert(pgtest.RelationID, outboxValues("basket", "B-1", []byte(`\x7b2261223a317d`))),
		pgtest.Commit(pglogrepl.LSN(0x100), pglogrepl.LSN(0x180), commitTime()),
	)

	_, err := replay(t, l, walData...)
	require.NoError(t, err)
	assert.Empty(t, pub.published)
}

func TestProcessRawMessageIgnoresUpdateAndDelete(t *testing.T) {
	pub := &fakePublisher{}
	l, _ := newTestListener(pub)

	walData := append(outboxTransaction(),
		pgtest.Insert(pgtest.RelationID, outboxValues("basket", "B-1", []byte(`\x7b2261223a317d`))),
		pgtest.Update(pgtest.RelationID,
			outboxValues("basket", "B-1", []byte(`\x7b2261223a317d`)),
			outboxValues("basket", "B-1", []byte(`\x7b2261223a327d`))),
		pgtest.Delete(pgtest.RelationID, outboxValues("basket", "B-1", []byte(`\x7b2261223a317d`))),
		pgtest.Commit(pglogrepl.LSN(0x100), pglogrepl.LSN(0x180), commitTime()),
	)

	_, err := replay(t, l, walData...)
	require.NoError(t, err)

	// The single INSERT in the transaction is published, the UPDATE and DELETE
	// that follow it are not.
	require.Len(t, pub.published, 1)
	assert.Equal(t, []byte(`{"a":1}`), pub.published[0].Value)
}

func TestProcessRawMessageRejectsEmptyTopic(t *testing.T) {
	pub := &fakePublisher{}
	l, _ := newTestListener(pub)

	walData := append(outboxTransaction(),
		pgtest.Insert(pgtest.RelationID, outboxValues("", "B-1", []byte(`\x7b2261223a317d`))),
		pgtest.Commit(pglogrepl.LSN(0x100), pglogrepl.LSN(0x180), commitTime()),
	)

	_, err := replay(t, l, walData...)
	require.NoError(t, err)
	assert.Empty(t, pub.published)
}

// TestProcessRawMessageKeepaliveDoesNotAckPastUnpublishedRows pins why the
// server's WAL end is not adopted into the acknowledged LSN: the heartbeat
// reports that LSN to the server, so adopting it would confirm rows that were
// never published.
func TestProcessRawMessageKeepaliveDoesNotAckPastUnpublishedRows(t *testing.T) {
	pub := &fakePublisher{}
	l, replication := newTestListener(pub)

	// A row is committed and published, moving the acknowledged LSN to the commit
	// frame.
	walData := append(outboxTransaction(),
		pgtest.Insert(pgtest.RelationID, outboxValues("basket", "B-1", []byte(`\x7b2261223a317d`))),
		pgtest.Commit(pglogrepl.LSN(0x100), pglogrepl.LSN(0x180), commitTime()),
	)

	end, err := replay(t, l, walData...)
	require.NoError(t, err)
	require.Len(t, pub.published, 1)

	// The server then reports WAL far ahead of anything published and asks for a
	// status update.
	keepalive := pgtest.Keepalive(end+0x1000, time.Now(), true)

	require.NoError(t, l.processRawMessage(context.Background(), keepalive, transaction.NewWAL(l.log), relation))

	assert.Equal(t, end, l.readLSN(), "the server's WAL end must not become the acknowledged LSN")
	require.Len(t, replication.statuses, 2)
	assert.Equal(t, end, replication.statuses[1].WALWritePosition)
}

func TestProcessRawMessageStopsWhenPublishFails(t *testing.T) {
	pub := &fakePublisher{err: errors.New("broker is down")}
	l, replication := newTestListener(pub)

	walData := append(outboxTransaction(),
		pgtest.Insert(pgtest.RelationID, outboxValues("basket", "B-1", []byte(`\x7b2261223a317d`))),
		pgtest.Commit(pglogrepl.LSN(0x100), pglogrepl.LSN(0x180), commitTime()),
	)

	end, err := replay(t, l, walData...)
	require.Error(t, err)
	assert.Contains(t, err.Error(), "broker is down")

	// Nothing is acknowledged: the transaction stays unconfirmed, so a restart is
	// asked for it again rather than skipping the row.
	assert.Empty(t, replication.statuses)
	assert.Less(t, l.readLSN(), end)
}
