package apis

// Event is one outbox row as the broker sees it: Topic is the row's topic
// column, Key its msg_key, Value its payload bytes exactly as the writer stored
// them. Three payload states pass through unjudged — bytes, zero bytes, and SQL
// NULL — because whether a service may write one is the service's schema
// decision, not this listener's.
//
// NullPayload is the one thing the bytes cannot say: Value is nil because the
// payload column was SQL NULL, not because it was empty. The two fields are one
// fact — NullPayload is only ever set together with a nil Value, and the
// publishers read the flag rather than the length. Kafka publishes it as a
// tombstone, the other brokers as an empty body plus a delete header.
type Event struct {
	Topic       string
	Key         []byte
	Value       []byte
	NullPayload bool
}
