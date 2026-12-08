package transaction

import (
	"errors"
	"fmt"
	"log/slog"
	"time"

	"shop/pgoutbox/apis"

	"github.com/jackc/pglogrepl"
)

// WAL transaction specified WAL message.
type WAL struct {
	log           *slog.Logger
	LSN           pglogrepl.LSN
	BeginTime     *time.Time
	CommitTime    *time.Time
	RelationStore map[uint32]RelationData
	Actions       []ActionData
}

var errRelationNotFound = errors.New("relation not found")

// NewWAL create and initialize new WAL transaction.
func NewWAL(log *slog.Logger) *WAL {
	const aproxData = 300

	return &WAL{
		log:           log,
		RelationStore: make(map[uint32]RelationData),
		Actions:       make([]ActionData, 0, aproxData),
	}
}

// Clear transaction data.
func (w *WAL) Clear() {
	w.CommitTime = nil
	w.BeginTime = nil
	w.Actions = nil
}

// CreateActionData create action from WAL message data.
func (w *WAL) CreateActionData(
	relationID uint32,
	oldTuple *pglogrepl.TupleData,
	newTuple *pglogrepl.TupleData,
	kind ActionKind,
) (a ActionData, err error) {
	rel, ok := w.RelationStore[relationID]
	if !ok {
		return a, errRelationNotFound
	}

	a = ActionData{
		Schema: rel.Schema,
		Table:  rel.Table,
		Kind:   kind,
	}

	if oldTuple != nil {
		oldColumns := make([]Column, 0, len(oldTuple.Columns))

		for num, col := range oldTuple.Columns {
			column := InitColumn(
				w.log,
				rel.Columns[num].name,
				nil,
				rel.Columns[num].valueType,
				rel.Columns[num].isKey,
			)

			if err = column.AssertValue(col.Data); err != nil {
				return a, err
			}

			oldColumns = append(oldColumns, column)
		}

		a.OldColumns = oldColumns
	}

	if newTuple != nil {
		newColumns := make([]Column, 0, len(newTuple.Columns))

		for num, col := range newTuple.Columns {
			column := InitColumn(
				w.log,
				rel.Columns[num].name,
				nil,
				rel.Columns[num].valueType,
				rel.Columns[num].isKey,
			)

			if err = column.AssertValue(col.Data); err != nil {
				return a, err
			}

			newColumns = append(newColumns, column)
		}

		a.NewColumns = newColumns
	}

	return a, nil
}

// Events shapes the transaction's outbox rows into the messages to publish: one
// per INSERT into relation, in the order the transaction made them. relation is
// the schema-qualified name the preflight resolved, so a table with the same name
// in another schema is not picked up. UPDATE and DELETE are ignored — a change to
// a stored row is not a new message, and the retention job that clears the table
// must not publish on its way out.
//
// A row that cannot become a message (an empty topic) is skipped and returned as
// a rejection: one bad row must not stop the stream or hide the rows behind it.
func (w *WAL) Events(relation string) (messages []apis.Event, rejected []error) {
	for _, action := range w.Actions {
		if action.Kind != ActionKindInsert || action.Schema+"."+action.Table != relation {
			continue
		}

		message, err := action.message()
		if err != nil {
			rejected = append(rejected, fmt.Errorf("%s: %w", relation, err))
			continue
		}

		messages = append(messages, message)
	}

	return messages, rejected
}

// message shapes one outbox row into what a broker takes: topic and msg_key
// verbatim, payload as the bytes the service wrote, and whether that payload was
// NULL rather than empty. An empty msg_key and an empty payload are published as
// written; only a missing topic is rejected, because there is no destination.
func (a ActionData) message() (apis.Event, error) {
	topic, err := a.text("topic")
	if err != nil {
		return apis.Event{}, err
	}

	if topic == "" {
		return apis.Event{}, errors.New("topic is empty")
	}

	key, err := a.text("msg_key")
	if err != nil {
		return apis.Event{}, err
	}

	value, null, err := a.payload()
	if err != nil {
		return apis.Event{}, err
	}

	return apis.Event{Topic: topic, Key: []byte(key), Value: value, NullPayload: null}, nil
}

// text returns the decoded value of the named column, empty when the column is
// SQL NULL.
func (a ActionData) text(name string) (string, error) {
	column, err := a.column(name)
	if err != nil {
		return "", err
	}

	if column.value == nil {
		return "", nil
	}

	value, ok := column.value.(string)
	if !ok {
		return "", fmt.Errorf("column %q decoded to %T, want text", name, column.value)
	}

	return value, nil
}

// payload returns the decoded payload and whether the column was SQL NULL. The
// second answer is carried separately because it cannot be read off the bytes:
// an empty payload decodes to a zero-length slice the service really wrote, and a
// NULL payload has no bytes at all — Kafka deletes the key on one and stores an
// empty value on the other.
func (a ActionData) payload() (value []byte, null bool, err error) {
	column, err := a.column("payload")
	if err != nil {
		return nil, false, err
	}

	if column.value == nil {
		return nil, true, nil
	}

	value, ok := column.value.([]byte)
	if !ok {
		return nil, false, fmt.Errorf("column %q decoded to %T, want bytea", "payload", column.value)
	}

	return value, false, nil
}

func (a ActionData) column(name string) (Column, error) {
	for _, column := range a.NewColumns {
		if column.name == name {
			return column, nil
		}
	}

	return Column{}, fmt.Errorf("column %q is missing from the relation", name)
}
