package publisher

import (
	"testing"

	"shop/pgoutbox/apis"

	"github.com/IBM/sarama"
	"github.com/stretchr/testify/assert"
	"github.com/stretchr/testify/require"
	"github.com/wagslane/go-rabbitmq"
)

// TestNewSaramaConfig pins the two Kafka behaviours the contract names: the key
// is what decides the partition, and a row counts as published only when every
// in-sync replica has it. The partitioner is compared against sarama's own hash
// partitioner for several keys, so switching back to a random one fails here
// instead of failing silently in production ordering.
func TestNewSaramaConfig(t *testing.T) {
	cfg, err := newSaramaConfig(apis.KafkaCfg{})
	require.NoError(t, err)

	assert.Equal(t, sarama.WaitForAll, cfg.Producer.RequiredAcks)
	assert.True(t, cfg.Producer.Return.Successes)

	const partitions = 16

	got := cfg.Producer.Partitioner("basket")
	want := sarama.NewHashPartitioner("basket")

	for _, key := range []string{"B-1", "B-2", "B-3", "basket-42", "", "tenant/7/order-1"} {
		gotPartition, err := got.Partition(producerMessage(apis.Event{Topic: "basket", Key: []byte(key)}), partitions)
		require.NoError(t, err)

		wantPartition, err := want.Partition(producerMessage(apis.Event{Topic: "basket", Key: []byte(key)}), partitions)
		require.NoError(t, err)

		assert.Equal(t, wantPartition, gotPartition, "key %q must hash like the reference partitioner", key)

		// The same key always lands on the same partition.
		again, err := got.Partition(producerMessage(apis.Event{Topic: "basket", Key: []byte(key)}), partitions)
		require.NoError(t, err)
		assert.Equal(t, gotPartition, again, "key %q must be stable", key)
	}
}

func TestProducerMessage(t *testing.T) {
	tests := []struct {
		name      string
		msg       apis.Event
		wantValue []byte
		wantNull  bool
	}{
		{
			name:      "bytes",
			msg:       apis.Event{Topic: "basket", Key: []byte("B-1"), Value: []byte(`{"a":1}`)},
			wantValue: []byte(`{"a":1}`),
		},
		{
			// A NULL payload is a tombstone: the record's value must be nil, which
			// is what a compacted topic forgets the key on.
			name:     "null payload is a tombstone",
			msg:      apis.Event{Topic: "basket", Key: []byte("K"), NullPayload: true},
			wantNull: true,
		},
		{
			// An empty payload is not a delete: it is a value of length zero, so it
			// has to stay a non-nil encoder holding zero bytes.
			name:      "empty payload is a value",
			msg:       apis.Event{Topic: "basket", Key: []byte("K"), Value: []byte{}},
			wantValue: []byte{},
		},
		{
			// What the WAL actually produces for an empty or NULL msg_key: a
			// zero-length key, which is not a null key.
			name:      "empty key is a value, not a null key",
			msg:       apis.Event{Topic: "basket", Key: []byte{}, Value: []byte(`{"a":1}`)},
			wantValue: []byte(`{"a":1}`),
		},
	}

	for _, tt := range tests {
		t.Run(tt.name, func(t *testing.T) {
			message := producerMessage(tt.msg)
			assert.Equal(t, tt.msg.Topic, message.Topic)

			key, err := message.Key.Encode()
			require.NoError(t, err)
			assert.Equal(t, tt.msg.Key, key)
			assert.NotNil(t, key, "a zero-length key must not become a null key")

			if tt.wantNull {
				// Compared as an interface, not with assert.Nil: a typed-nil
				// sarama.ByteEncoder is nil to reflection and still an encoder, and it
				// is the interface itself that has to be nil for the record value to be
				// null.
				assert.True(t, message.Value == nil, "a tombstone carries no encoder at all")

				return
			}

			require.NotNil(t, message.Value)

			value, err := message.Value.Encode()
			require.NoError(t, err)
			assert.Equal(t, tt.wantValue, value)
			assert.NotNil(t, value)
		})
	}
}

// TestNewMessage pins the NATS mapping: subject = topic, msg_key in the header,
// payload untouched. NATS has no tombstone, so a NULL payload is an empty body
// with the payload_null header and an empty payload is an empty body without it.
func TestNewMessage(t *testing.T) {
	message := newMessage(apis.Event{Topic: "basket", Key: []byte("B-1"), Value: []byte(`{"a":1}`)})

	assert.Equal(t, "basket", message.Subject)
	assert.Equal(t, []string{"B-1"}, message.Header[MsgKeyHeader])
	assert.Empty(t, message.Header.Values(NullPayloadHeader))
	assert.Equal(t, []byte(`{"a":1}`), message.Data)

	tombstone := newMessage(apis.Event{Topic: "basket", Key: []byte("B-1"), NullPayload: true})

	assert.Equal(t, "basket", tombstone.Subject)
	assert.Equal(t, []string{"B-1"}, tombstone.Header[MsgKeyHeader])
	assert.Equal(t, []string{"true"}, tombstone.Header.Values(NullPayloadHeader))
	assert.Empty(t, tombstone.Data)

	empty := newMessage(apis.Event{Topic: "basket", Key: []byte("B-1"), Value: []byte{}})

	assert.Empty(t, empty.Header.Values(NullPayloadHeader), "an empty payload is not a delete")
	assert.Empty(t, empty.Data)
}

// TestHeaders pins the RabbitMQ mapping of msg_key, and that only a NULL payload
// carries the delete header. The routing key is the topic and is not asserted
// here: headers() does not see it.
func TestHeaders(t *testing.T) {
	assert.Equal(t, rabbitmq.Table{MsgKeyHeader: "B-1"}, headers(apis.Event{Key: []byte("B-1"), Value: []byte{}}))

	withDelete := headers(apis.Event{Key: []byte("B-1"), NullPayload: true})
	assert.Equal(t, "B-1", withDelete[MsgKeyHeader])
	assert.Equal(t, "true", withDelete[NullPayloadHeader])
}
