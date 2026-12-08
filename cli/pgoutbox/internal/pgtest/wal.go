// Package pgtest encodes the pgoutput protocol messages a PostgreSQL primary
// sends, so the parser and the listener can be tested on the bytes they see in
// production without a database.
package pgtest

import (
	"encoding/binary"
	"time"

	"github.com/jackc/pglogrepl"
)

// Column is one column of a relation, as the relation message describes it.
type Column struct {
	Name     string
	DataType uint32
	TypeMod  int32
	Key      bool
}

// RelationID is the relation the tests use when they do not care.
const RelationID = uint32(16385)

// Relation returns a RelationMessage.
func Relation(relationID uint32, namespace, name string, columns []Column) []byte {
	msg := []byte{'R'}
	msg = binary.BigEndian.AppendUint32(msg, relationID)
	msg = append(msg, namespace...)
	msg = append(msg, 0)
	msg = append(msg, name...)
	msg = append(msg, 0)
	// Replica identity default: an INSERT carries the whole row anyway.
	msg = append(msg, 'd')
	msg = binary.BigEndian.AppendUint16(msg, uint16(len(columns)))

	for _, column := range columns {
		if column.Key {
			msg = append(msg, 1)
		} else {
			msg = append(msg, 0)
		}

		msg = append(msg, column.Name...)
		msg = append(msg, 0)
		msg = binary.BigEndian.AppendUint32(msg, column.DataType)
		msg = binary.BigEndian.AppendUint32(msg, uint32(column.TypeMod))
	}

	return msg
}

// Insert returns an InsertMessage. A nil value is SQL NULL.
func Insert(relationID uint32, values [][]byte) []byte {
	msg := []byte{'I'}
	msg = binary.BigEndian.AppendUint32(msg, relationID)

	return append(msg, tuple('N', values)...)
}

// Update returns an UpdateMessage carrying the key of the old row and the whole
// new row, which is what an UPDATE under REPLICA IDENTITY DEFAULT produces.
func Update(relationID uint32, oldValues, newValues [][]byte) []byte {
	msg := []byte{'U'}
	msg = binary.BigEndian.AppendUint32(msg, relationID)
	msg = append(msg, tuple('K', oldValues)...)

	return append(msg, tuple('N', newValues)...)
}

// Delete returns a DeleteMessage carrying the key of the deleted row.
func Delete(relationID uint32, oldValues [][]byte) []byte {
	msg := []byte{'D'}
	msg = binary.BigEndian.AppendUint32(msg, relationID)

	return append(msg, tuple('K', oldValues)...)
}

// Begin returns a BeginMessage, which is what carries the transaction LSN.
func Begin(finalLSN pglogrepl.LSN, commitTime time.Time, xid uint32) []byte {
	msg := []byte{'B'}
	msg = binary.BigEndian.AppendUint64(msg, uint64(finalLSN))
	msg = binary.BigEndian.AppendUint64(msg, uint64(pgTime(commitTime)))
	msg = binary.BigEndian.AppendUint32(msg, xid)

	return msg
}

// Commit returns a CommitMessage, which is what tells the listener the
// transaction is complete.
func Commit(commitLSN, transactionEndLSN pglogrepl.LSN, commitTime time.Time) []byte {
	msg := []byte{'C', 0}
	msg = binary.BigEndian.AppendUint64(msg, uint64(commitLSN))
	msg = binary.BigEndian.AppendUint64(msg, uint64(transactionEndLSN))
	msg = binary.BigEndian.AppendUint64(msg, uint64(pgTime(commitTime)))

	return msg
}

// XLogData frames a pgoutput message the way the replication stream does.
func XLogData(walStart, walEnd pglogrepl.LSN, serverTime time.Time, walData []byte) []byte {
	msg := []byte{'w'}
	msg = binary.BigEndian.AppendUint64(msg, uint64(walStart))
	msg = binary.BigEndian.AppendUint64(msg, uint64(walEnd))
	msg = binary.BigEndian.AppendUint64(msg, uint64(pgTime(serverTime)))

	return append(msg, walData...)
}

// Keepalive frames a PrimaryKeepaliveMessage, which carries the server's WAL end
// rather than any data, and asks for a status update when reply is set.
func Keepalive(serverWALEnd pglogrepl.LSN, serverTime time.Time, reply bool) []byte {
	msg := []byte{'k'}
	msg = binary.BigEndian.AppendUint64(msg, uint64(serverWALEnd))
	msg = binary.BigEndian.AppendUint64(msg, uint64(pgTime(serverTime)))

	if reply {
		return append(msg, 1)
	}

	return append(msg, 0)
}

// tuple encodes a TupleData with the given tuple type marker. A nil value is
// SQL NULL.
func tuple(marker byte, values [][]byte) []byte {
	msg := []byte{marker}
	msg = binary.BigEndian.AppendUint16(msg, uint16(len(values)))

	for _, value := range values {
		if value == nil {
			msg = append(msg, 'n')

			continue
		}

		msg = append(msg, 't')
		msg = binary.BigEndian.AppendUint32(msg, uint32(len(value)))
		msg = append(msg, value...)
	}

	return msg
}

// pgTime converts to PostgreSQL's epoch, counting microseconds from 2000-01-01.
func pgTime(t time.Time) int64 {
	return t.Sub(time.Date(2000, 1, 1, 0, 0, 0, 0, time.UTC)).Microseconds()
}
