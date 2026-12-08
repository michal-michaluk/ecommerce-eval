package transaction

import (
	"testing"
	"time"

	"github.com/jackc/pglogrepl"
	"github.com/stretchr/testify/assert"
	"github.com/stretchr/testify/require"
)

func TestWalTransaction_CreateActionData(t *testing.T) {
	logger := testLogger()
	now := time.Now()

	relation := RelationData{
		Schema: "public",
		Table:  "users",
		Columns: []Column{
			{log: logger, name: "id", value: 5, valueType: Int4OID, isKey: true},
		},
	}

	t.Run("success", func(t *testing.T) {
		wal := WAL{
			log:           logger,
			LSN:           pglogrepl.LSN(10),
			BeginTime:     &now,
			CommitTime:    &now,
			RelationStore: map[uint32]RelationData{10: relation},
		}

		action, err := wal.CreateActionData(
			10,
			&pglogrepl.TupleData{Columns: []*pglogrepl.TupleDataColumn{{DataType: 't', Data: []byte("80")}}},
			&pglogrepl.TupleData{Columns: []*pglogrepl.TupleDataColumn{{DataType: 't', Data: []byte("11")}}},
			ActionKindUpdate,
		)
		require.NoError(t, err)

		assert.Equal(t, ActionData{
			Schema: "public",
			Table:  "users",
			Kind:   ActionKindUpdate,
			OldColumns: []Column{
				{log: logger, name: "id", value: 80, valueType: Int4OID, isKey: true},
			},
			NewColumns: []Column{
				{log: logger, name: "id", value: 11, valueType: Int4OID, isKey: true},
			},
		}, action)
	})

	t.Run("relation not exists", func(t *testing.T) {
		wal := WAL{
			log:           logger,
			LSN:           pglogrepl.LSN(10),
			BeginTime:     &now,
			CommitTime:    &now,
			RelationStore: map[uint32]RelationData{11: relation},
		}

		_, err := wal.CreateActionData(10, nil, nil, ActionKindUpdate)
		assert.ErrorIs(t, err, errRelationNotFound)
	})
}

func TestColumn_AssertValue(t *testing.T) {
	logger := testLogger()

	tests := []struct {
		name      string
		valueType int
		src       []byte
		want      any
		wantErr   bool
	}{
		{name: "bool", valueType: BoolOID, src: []byte("t"), want: true},
		{name: "int2", valueType: Int2OID, src: []byte("555"), want: 555},
		{name: "int8", valueType: Int8OID, src: []byte("555"), want: int64(555)},
		{name: "text", valueType: TextOID, src: []byte("hello"), want: "hello"},
		{name: "bytea", valueType: ByteaOID, src: []byte(`\x7b2261223a317d`), want: []byte(`{"a":1}`)},
		{name: "bytea empty", valueType: ByteaOID, src: []byte(`\x`), want: []byte{}},
		{name: "bytea not hex", valueType: ByteaOID, src: []byte(`\001\002`), wantErr: true},
		{
			name:      "timestamp",
			valueType: TimestampOID,
			src:       []byte("2022-08-27 17:44:01"),
			want:      time.Date(2022, 8, 27, 17, 44, 1, 0, time.UTC),
		},
		{
			name:      "timestamp with tz",
			valueType: TimestamptzOID,
			src:       []byte("2022-08-27 17:44:58.083316+00"),
			want:      time.Date(2022, 8, 27, 17, 44, 58, 83316000, time.UTC),
		},
		{name: "jsonb", valueType: JSONBOID, src: []byte(`{"name":"jsonb"}`), want: map[string]any{"name": "jsonb"}},
		{name: "jsonb array", valueType: JSONBOID, src: []byte(`["tag1", "tag2"]`), want: []any{"tag1", "tag2"}},
		{name: "jsonb nil", valueType: JSONBOID, src: nil, want: nil},
		{name: "jsonb array empty", valueType: JSONBOID, src: []byte(`[]`), want: []any{}},
		{name: "date", valueType: DateOID, src: []byte(`1980-03-19`), want: "1980-03-19"},
		{name: "unknown", valueType: 1, src: []byte("2020-10-12"), want: "2020-10-12"},
	}

	for _, tt := range tests {
		t.Run(tt.name, func(t *testing.T) {
			column := InitColumn(logger, "col", nil, tt.valueType, false)

			err := column.AssertValue(tt.src)
			if tt.wantErr {
				require.Error(t, err)

				return
			}

			require.NoError(t, err)
			assert.Equal(t, tt.want, column.value)
		})
	}
}
