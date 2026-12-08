package publisher

import (
	"context"
	"fmt"

	"shop/pgoutbox/apis"

	"github.com/wagslane/go-rabbitmq"
)

// contentType is the honest description of an outbox payload: the listener does
// not know what the service wrote, it forwards the bytes.
const contentType = "application/octet-stream"

// RabbitPublisher represent event publisher for RabbitMQ.
type RabbitPublisher struct {
	exchange  string
	conn      *rabbitmq.Conn
	publisher *rabbitmq.Publisher
}

// NewRabbit declares the exchange and returns the publisher.
func NewRabbit(cfg apis.RabbitMQCfg, address string) (*RabbitPublisher, error) {
	conn, err := rabbitmq.NewConn(address)
	if err != nil {
		return nil, fmt.Errorf("new conn: %w", err)
	}

	publisher, err := rabbitmq.NewPublisher(
		conn,
		rabbitmq.WithPublisherOptionsLogging,
		rabbitmq.WithPublisherOptionsExchangeName(cfg.Exchange),
		rabbitmq.WithPublisherOptionsExchangeDeclare,
		rabbitmq.WithPublisherOptionsExchangeKind("topic"),
		rabbitmq.WithPublisherOptionsExchangeDurable,
	)
	if err != nil {
		_ = conn.Close()

		return nil, fmt.Errorf("publisher: %w", err)
	}

	return &RabbitPublisher{exchange: cfg.Exchange, conn: conn, publisher: publisher}, nil
}

// Publish sends the row with the row's topic as the routing key and the row's
// msg_key in the msg_key header.
func (p *RabbitPublisher) Publish(ctx context.Context, msg apis.Event) error {
	return p.publisher.PublishWithContext(
		ctx,
		msg.Value,
		[]string{msg.Topic},
		rabbitmq.WithPublishOptionsContentType(contentType),
		rabbitmq.WithPublishOptionsHeaders(headers(msg)),
		rabbitmq.WithPublishOptionsExchange(p.exchange),
	)
}

// headers carries the row's msg_key, which RabbitMQ has no record key of its own
// to hold, and marks a NULL payload: RabbitMQ has no tombstone, so a delete is an
// empty body plus the payload_null header rather than a null value.
func headers(msg apis.Event) rabbitmq.Table {
	table := rabbitmq.Table{MsgKeyHeader: string(msg.Key)}

	if msg.NullPayload {
		table[NullPayloadHeader] = "true"
	}

	return table
}

// Close represent finalization for RabbitMQ publisher.
func (p *RabbitPublisher) Close() error {
	if err := p.conn.Close(); err != nil {
		return fmt.Errorf("connection close: %w", err)
	}

	p.publisher.Close()

	return nil
}
