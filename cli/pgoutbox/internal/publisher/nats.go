package publisher

import (
	"context"
	"fmt"

	"shop/pgoutbox/apis"

	"github.com/nats-io/nats.go"
)

// NatsPublisher represent event publisher.
type NatsPublisher struct {
	conn *nats.Conn
	js   nats.JetStreamContext
}

// NewNats connects to the server and returns the publisher. JetStream is
// required: the publisher waits for the server to store the message, and a plain
// NATS core publish would report success before anything is kept.
func NewNats(cfg apis.NATSCfg, address string) (*NatsPublisher, error) {
	var opts []nats.Option
	if cfg.Creds != "" {
		opts = append(opts, nats.UserCredentials(cfg.Creds))
	}

	conn, err := nats.Connect(address, opts...)
	if err != nil {
		return nil, fmt.Errorf("nats connection: %w", err)
	}

	js, err := conn.JetStream()
	if err != nil {
		conn.Close()

		return nil, fmt.Errorf("jet stream: %w", err)
	}

	return &NatsPublisher{conn: conn, js: js}, nil
}

// Publish sends the row with the row's topic as the subject and the row's
// msg_key in the msg_key header, which JetStream stores with the message.
func (n *NatsPublisher) Publish(_ context.Context, msg apis.Event) error {
	if _, err := n.js.PublishMsg(newMessage(msg)); err != nil {
		return fmt.Errorf("publish %q: %w", msg.Topic, err)
	}

	return nil
}

// newMessage is one outbox row as a NATS message. NATS has no record key of its
// own, so msg_key travels as a header, and it has no tombstone either: a NULL
// payload travels as an empty body plus the payload_null header, which is the
// only thing that tells it apart from an empty payload.
func newMessage(msg apis.Event) *nats.Msg {
	message := &nats.Msg{
		Subject: msg.Topic,
		Header:  nats.Header{MsgKeyHeader: []string{string(msg.Key)}},
		Data:    msg.Value,
	}

	if msg.NullPayload {
		message.Header.Set(NullPayloadHeader, "true")
	}

	return message
}

// Close connection.
func (n *NatsPublisher) Close() error {
	n.conn.Close()

	return nil
}
