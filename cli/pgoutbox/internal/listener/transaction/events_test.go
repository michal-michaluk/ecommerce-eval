package transaction

import (
	"testing"
	"time"

	"shop/pgoutbox/internal/pgtest"

	"github.com/jackc/pglogrepl"
	"github.com/stretchr/testify/assert"
	"github.com/stretchr/testify/require"
)

// outboxRelation is the table the services write in their business transaction.
func outboxRelation() []pgtest.Column {
	return []pgtest.Column{
		{Name: "id", DataType: Int8OID, TypeMod: -1, Key: true},
		{Name: "topic", DataType: TextOID, TypeMod: -1},
		{Name: "msg_key", DataType: TextOID, TypeMod: -1},
		{Name: "payload", DataType: ByteaOID, TypeMod: -1},
		{Name: "headers", DataType: JSONBOID, TypeMod: -1},
		{Name: "created_at", DataType: TimestamptzOID, TypeMod: -1},
		{Name: "published_at", DataType: TimestamptzOID, TypeMod: -1},
		{Name: "attempts", DataType: Int4OID, TypeMod: -1},
		{Name: "last_error", DataType: TextOID, TypeMod: -1},
	}
}

// outboxRow is one row as PostgreSQL sends it through pgoutput: everything text,
// the bytea column as the hex literal the server produces.
func outboxRow(topic, key string, payload []byte) [][]byte {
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

// transaction parses the pgoutput messages of one transaction into a WAL and
// returns it once the commit message has been seen.
func transaction(t *testing.T, messages ...[]byte) *WAL {
	t.Helper()

	logger := testLogger()
	parser := NewParser(logger)
	wal := NewWAL(logger)

	for _, message := range messages {
		require.NoError(t, parser.ParseWalMessage(message, wal))
	}

	return wal
}

func TestWAL_Events_OutboxRow(t *testing.T) {
	wal := transaction(t,
		pgtest.Begin(pglogrepl.LSN(0x17843B8), time.Date(2024, 1, 15, 10, 30, 0, 0, time.UTC), 1),
		pgtest.Relation(pgtest.RelationID, "public", "outbox", outboxRelation()),
		pgtest.Insert(pgtest.RelationID, outboxRow("basket", "B-1", []byte(`\x7b2261223a317d`))),
		pgtest.Commit(pglogrepl.LSN(0x17843B8), pglogrepl.LSN(0x17843C0), time.Date(2024, 1, 15, 10, 30, 0, 0, time.UTC)),
	)

	messages, rejected := wal.Events("public.outbox")

	require.Empty(t, rejected)
	require.Len(t, messages, 1)
	assert.Equal(t, "basket", messages[0].Topic)
	assert.Equal(t, []byte("B-1"), messages[0].Key)
	assert.Equal(t, []byte(`{"a":1}`), messages[0].Value)
	assert.False(t, messages[0].NullPayload)
}

// TestWAL_Events_PayloadStates proves the three payload states stay apart all the
// way from the WAL message: bytes are carried verbatim, an empty payload is a
// zero-length value the writer stored, and a NULL payload is reported as such —
// which is what a broker turns into a tombstone. Collapsing NULL into empty loses
// the delete.
func TestWAL_Events_PayloadStates(t *testing.T) {
	tests := []struct {
		name string
		// payload is one row's payload column as pgoutput sends it.
		payload  []byte
		wantNull bool
		want     []byte
	}{
		{name: "bytes", payload: []byte(`\x7b2261223a317d`), want: []byte(`{"a":1}`)},
		{name: "empty bytes", payload: []byte(`\x`), want: []byte{}},
		{name: "sql null", payload: nil, wantNull: true},
	}

	for _, tt := range tests {
		t.Run(tt.name, func(t *testing.T) {
			wal := transaction(t,
				pgtest.Begin(pglogrepl.LSN(0x17843B8), time.Date(2024, 1, 15, 10, 30, 0, 0, time.UTC), 1),
				pgtest.Relation(pgtest.RelationID, "public", "outbox", outboxRelation()),
				pgtest.Insert(pgtest.RelationID, outboxRow("fulfillment-process", "OP-1", tt.payload)),
				pgtest.Commit(pglogrepl.LSN(0x17843B8), pglogrepl.LSN(0x17843C0), time.Date(2024, 1, 15, 10, 30, 0, 0, time.UTC)),
			)

			messages, rejected := wal.Events("public.outbox")

			require.Empty(t, rejected)
			require.Len(t, messages, 1)
			assert.Equal(t, "fulfillment-process", messages[0].Topic)
			assert.Equal(t, []byte("OP-1"), messages[0].Key)
			assert.Equal(t, tt.wantNull, messages[0].NullPayload)
			assert.Equal(t, tt.want, messages[0].Value)

			if tt.wantNull {
				assert.Nil(t, messages[0].Value)

				return
			}

			assert.NotNil(t, messages[0].Value, "an empty payload is still a value")
		})
	}
}

// TestWAL_Events_PublishesEmptyKeyAsWritten pins the neutrality of the row: only
// a missing topic is rejected, because there is nowhere to send it. An empty
// msg_key is published as written and a NULL msg_key is an empty key — both are
// legal records.
func TestWAL_Events_PublishesEmptyKeyAsWritten(t *testing.T) {
	wal := transaction(t,
		pgtest.Begin(pglogrepl.LSN(0x17843B8), time.Date(2024, 1, 15, 10, 30, 0, 0, time.UTC), 1),
		pgtest.Relation(pgtest.RelationID, "public", "outbox", outboxRelation()),
		pgtest.Insert(pgtest.RelationID, outboxRow("basket", "", []byte(`\x7b2261223a317d`))),
		pgtest.Insert(pgtest.RelationID, outboxRow("basket", "B-2", nil)),
		pgtest.Commit(pglogrepl.LSN(0x17843B8), pglogrepl.LSN(0x17843C0), time.Date(2024, 1, 15, 10, 30, 0, 0, time.UTC)),
	)

	messages, rejected := wal.Events("public.outbox")

	require.Empty(t, rejected)
	require.Len(t, messages, 2)
	assert.Empty(t, messages[0].Key)
	assert.NotNil(t, messages[0].Key, "a NULL msg_key is a zero-length key, not a null key")
	assert.Equal(t, []byte("B-2"), messages[1].Key)
	assert.True(t, messages[1].NullPayload)
}

func TestWAL_Events_IgnoresUpdateAndDelete(t *testing.T) {
	wal := transaction(t,
		pgtest.Begin(pglogrepl.LSN(0x17843B8), time.Date(2024, 1, 15, 10, 30, 0, 0, time.UTC), 1),
		pgtest.Relation(pgtest.RelationID, "public", "outbox", outboxRelation()),
		// The retention job deletes published rows, and nothing ever updates one.
		pgtest.Update(pgtest.RelationID,
			outboxRow("basket", "B-1", []byte(`\x7b2261223a317d`)),
			outboxRow("basket", "B-1", []byte(`\x7b2261223a327d`))),
		pgtest.Delete(pgtest.RelationID, outboxRow("basket", "B-1", []byte(`\x7b2261223a317d`))),
		pgtest.Commit(pglogrepl.LSN(0x17843B8), pglogrepl.LSN(0x17843C0), time.Date(2024, 1, 15, 10, 30, 0, 0, time.UTC)),
	)

	messages, rejected := wal.Events("public.outbox")

	assert.Empty(t, messages)
	assert.Empty(t, rejected)
}

func TestWAL_Events_IgnoresOtherTables(t *testing.T) {
	wal := transaction(t,
		pgtest.Begin(pglogrepl.LSN(0x17843B8), time.Date(2024, 1, 15, 10, 30, 0, 0, time.UTC), 1),
		pgtest.Relation(pgtest.RelationID, "public", "basket", outboxRelation()),
		pgtest.Insert(pgtest.RelationID, outboxRow("basket", "B-1", []byte(`\x7b2261223a317d`))),
		pgtest.Commit(pglogrepl.LSN(0x17843B8), pglogrepl.LSN(0x17843C0), time.Date(2024, 1, 15, 10, 30, 0, 0, time.UTC)),
	)

	messages, rejected := wal.Events("public.outbox")

	assert.Empty(t, messages)
	assert.Empty(t, rejected)
}

func TestWAL_Events_IgnoresSameTableInAnotherSchema(t *testing.T) {
	wal := transaction(t,
		pgtest.Begin(pglogrepl.LSN(0x17843B8), time.Date(2024, 1, 15, 10, 30, 0, 0, time.UTC), 1),
		pgtest.Relation(pgtest.RelationID, "reporting", "outbox", outboxRelation()),
		pgtest.Insert(pgtest.RelationID, outboxRow("basket", "B-1", []byte(`\x7b2261223a317d`))),
		pgtest.Commit(pglogrepl.LSN(0x17843B8), pglogrepl.LSN(0x17843C0), time.Date(2024, 1, 15, 10, 30, 0, 0, time.UTC)),
	)

	messages, rejected := wal.Events("public.outbox")

	assert.Empty(t, messages)
	assert.Empty(t, rejected)
}

func TestWAL_Events_RejectsEmptyTopic(t *testing.T) {
	wal := transaction(t,
		pgtest.Begin(pglogrepl.LSN(0x17843B8), time.Date(2024, 1, 15, 10, 30, 0, 0, time.UTC), 1),
		pgtest.Relation(pgtest.RelationID, "public", "outbox", outboxRelation()),
		pgtest.Insert(pgtest.RelationID, outboxRow("", "B-1", []byte(`\x7b2261223a317d`))),
		pgtest.Insert(pgtest.RelationID, outboxRow("basket", "B-2", []byte(`\x7b2261223a327d`))),
		pgtest.Commit(pglogrepl.LSN(0x17843B8), pglogrepl.LSN(0x17843C0), time.Date(2024, 1, 15, 10, 30, 0, 0, time.UTC)),
	)

	messages, rejected := wal.Events("public.outbox")

	require.Len(t, rejected, 1)
	assert.Contains(t, rejected[0].Error(), "topic is empty")

	// The row behind the rejected one is still published.
	require.Len(t, messages, 1)
	assert.Equal(t, "basket", messages[0].Topic)
	assert.Equal(t, []byte("B-2"), messages[0].Key)
}

func TestWAL_Events_RejectsMissingColumn(t *testing.T) {
	columns := []pgtest.Column{
		{Name: "id", DataType: Int8OID, TypeMod: -1, Key: true},
		{Name: "topic", DataType: TextOID, TypeMod: -1},
		{Name: "msg_key", DataType: TextOID, TypeMod: -1},
	}

	wal := transaction(t,
		pgtest.Begin(pglogrepl.LSN(0x17843B8), time.Date(2024, 1, 15, 10, 30, 0, 0, time.UTC), 1),
		pgtest.Relation(pgtest.RelationID, "public", "outbox", columns),
		pgtest.Insert(pgtest.RelationID, [][]byte{[]byte("1"), []byte("basket"), []byte("B-1")}),
		pgtest.Commit(pglogrepl.LSN(0x17843B8), pglogrepl.LSN(0x17843C0), time.Date(2024, 1, 15, 10, 30, 0, 0, time.UTC)),
	)

	messages, rejected := wal.Events("public.outbox")

	assert.Empty(t, messages)
	require.Len(t, rejected, 1)
	assert.Contains(t, rejected[0].Error(), `column "payload" is missing`)
}

func TestDecodeBytea(t *testing.T) {
	tests := []struct {
		name    string
		src     string
		want    []byte
		wantErr bool
	}{
		{name: "json payload", src: `\x7b2261223a317d`, want: []byte(`{"a":1}`)},
		{name: "empty", src: `\x`, want: []byte{}},
		{name: "binary", src: `\x00ff10`, want: []byte{0x00, 0xff, 0x10}},
		{name: "escape format refused", src: `\000\377`, wantErr: true},
		{name: "odd hex digits", src: `\x7b2`, wantErr: true},
		{name: "not hex", src: `\xzz`, wantErr: true},
	}

	for _, tt := range tests {
		t.Run(tt.name, func(t *testing.T) {
			got, err := decodeBytea(tt.src)
			if tt.wantErr {
				require.Error(t, err)

				return
			}

			require.NoError(t, err)
			assert.Equal(t, tt.want, got)
		})
	}
}
