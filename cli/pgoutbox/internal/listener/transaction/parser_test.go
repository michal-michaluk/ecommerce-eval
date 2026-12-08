package transaction

import (
	"io"
	"log/slog"
	"testing"
	"time"

	"shop/pgoutbox/internal/pgtest"

	"github.com/jackc/pglogrepl"
	"github.com/stretchr/testify/assert"
	"github.com/stretchr/testify/require"
)

func testLogger() *slog.Logger {
	return slog.New(slog.NewJSONHandler(io.Discard, nil))
}

func TestParser(t *testing.T) {
	logger := testLogger()

	tests := []struct {
		name      string
		setupWAL  func() *WAL
		buildMsg  func() []byte
		assertion func(t *testing.T, wal *WAL, err error)
	}{
		{
			name:     "ParseWalMessage_BeginMessage",
			setupWAL: func() *WAL { return NewWAL(logger) },
			buildMsg: func() []byte {
				return pgtest.Begin(pglogrepl.LSN(0x17843B8), time.Date(2024, 1, 15, 10, 30, 0, 0, time.UTC), 12345)
			},
			assertion: func(t *testing.T, wal *WAL, err error) {
				assert.NoError(t, err)
				assert.Equal(t, pglogrepl.LSN(0x17843B8), wal.LSN)
				assert.NotNil(t, wal.BeginTime)
				assert.WithinDuration(t, time.Date(2024, 1, 15, 10, 30, 0, 0, time.UTC), *wal.BeginTime, time.Microsecond)
			},
		},
		{
			name: "ParseWalMessage_CommitMessage",
			setupWAL: func() *WAL {
				wal := NewWAL(logger)
				wal.LSN = pglogrepl.LSN(0x17843B8)

				return wal
			},
			buildMsg: func() []byte {
				commitTime := time.Date(2024, 1, 15, 10, 30, 0, 0, time.UTC)

				return pgtest.Commit(pglogrepl.LSN(0x17843B8), pglogrepl.LSN(0x17843C0), commitTime)
			},
			assertion: func(t *testing.T, wal *WAL, err error) {
				assert.NoError(t, err)
				assert.NotNil(t, wal.CommitTime)
				assert.WithinDuration(t, time.Date(2024, 1, 15, 10, 30, 0, 0, time.UTC), *wal.CommitTime, time.Microsecond)
			},
		},
		{
			name: "ParseWalMessage_CommitMessage_LSNMismatch",
			setupWAL: func() *WAL {
				wal := NewWAL(logger)
				wal.LSN = pglogrepl.LSN(0x17843C0)

				return wal
			},
			buildMsg: func() []byte {
				commitTime := time.Date(2024, 1, 15, 10, 30, 0, 0, time.UTC)

				return pgtest.Commit(pglogrepl.LSN(0x17843B8), pglogrepl.LSN(0x17843B8), commitTime)
			},
			assertion: func(t *testing.T, _ *WAL, err error) {
				assert.ErrorIs(t, err, ErrMessageLost)
			},
		},
		{
			name: "ParseWalMessage_RelationMessage",
			setupWAL: func() *WAL {
				wal := NewWAL(logger)
				wal.LSN = pglogrepl.LSN(0x17843B8)

				return wal
			},
			buildMsg: func() []byte {
				return pgtest.Relation(pgtest.RelationID, "public", "users", []pgtest.Column{
					{Name: "id", DataType: Int4OID, TypeMod: -1, Key: true},
					{Name: "name", DataType: TextOID, TypeMod: -1},
					{Name: "email", DataType: VarcharOID, TypeMod: -1},
				})
			},
			assertion: func(t *testing.T, wal *WAL, err error) {
				assert.NoError(t, err)
				assert.Contains(t, wal.RelationStore, pgtest.RelationID)

				rel := wal.RelationStore[pgtest.RelationID]
				assert.Equal(t, "public", rel.Schema)
				assert.Equal(t, "users", rel.Table)
				assert.Len(t, rel.Columns, 3)
				assert.Equal(t, "id", rel.Columns[0].name)
				assert.True(t, rel.Columns[0].isKey)
				assert.Equal(t, "name", rel.Columns[1].name)
				assert.False(t, rel.Columns[1].isKey)
			},
		},
		{
			name:     "ParseWalMessage_RelationMessage_NoLSN",
			setupWAL: func() *WAL { return NewWAL(logger) },
			buildMsg: func() []byte {
				return pgtest.Relation(pgtest.RelationID, "public", "users", nil)
			},
			assertion: func(t *testing.T, _ *WAL, err error) {
				assert.ErrorIs(t, err, ErrMessageLost)
			},
		},
		{
			name: "ParseWalMessage_InsertMessage",
			setupWAL: func() *WAL {
				wal := NewWAL(logger)
				wal.LSN = pglogrepl.LSN(0x17843B8)
				wal.RelationStore[pgtest.RelationID] = RelationData{
					Schema: "public",
					Table:  "users",
					Columns: []Column{
						InitColumn(logger, "id", nil, Int4OID, true),
						InitColumn(logger, "name", nil, TextOID, false),
						InitColumn(logger, "email", nil, VarcharOID, false),
					},
				}

				return wal
			},
			buildMsg: func() []byte {
				return pgtest.Insert(pgtest.RelationID, [][]byte{
					[]byte("1"),
					[]byte("John Doe"),
					[]byte("john@example.com"),
				})
			},
			assertion: func(t *testing.T, wal *WAL, err error) {
				assert.NoError(t, err)
				require.Len(t, wal.Actions, 1)

				action := wal.Actions[0]
				assert.Equal(t, "public", action.Schema)
				assert.Equal(t, "users", action.Table)
				assert.Equal(t, ActionKindInsert, action.Kind)
				assert.Len(t, action.NewColumns, 3)
				assert.Equal(t, 1, action.NewColumns[0].value)
				assert.Equal(t, "John Doe", action.NewColumns[1].value)
				assert.Equal(t, "john@example.com", action.NewColumns[2].value)
			},
		},
		{
			name:     "ParseWalMessage_EmptyMessage",
			setupWAL: func() *WAL { return NewWAL(logger) },
			buildMsg: func() []byte {
				return []byte{}
			},
			assertion: func(t *testing.T, _ *WAL, err error) {
				assert.ErrorIs(t, err, ErrEmptyWALMessage)
			},
		},
	}

	for _, tt := range tests {
		t.Run(tt.name, func(t *testing.T) {
			parser := NewParser(logger)
			wal := tt.setupWAL()

			err := parser.ParseWalMessage(tt.buildMsg(), wal)
			tt.assertion(t, wal, err)
		})
	}
}
