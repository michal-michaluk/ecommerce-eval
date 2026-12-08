package publisher

import (
	"context"

	"shop/pgoutbox/apis"
)

const (
	// MsgKeyHeader carries the row's msg_key for the brokers that have no record
	// key of their own: NATS and RabbitMQ. Kafka does not need it — there the key is
	// part of the record.
	MsgKeyHeader = "msg_key"
	// NullPayloadHeader marks a row whose payload was SQL NULL: the brokers without
	// a tombstone publish an empty body and set this header to "true". A consumer
	// reading a body of zero length can therefore still tell "the writer stored an
	// empty payload" (no header) from "the writer asked for a delete" (header set).
	// Kafka does not need it: there a NULL payload is the record's nil value.
	NullPayloadHeader = "payload_null"
)

// Publisher sends one outbox row to a broker. The row is passed on unjudged: it
// is the publisher that maps a NULL payload to whatever its broker calls a delete.
type Publisher interface {
	// Publish sends msg to msg.Topic, keyed by msg.Key.
	Publish(ctx context.Context, msg apis.Event) error
	Close() error
}
