package publisher

import (
	"context"
	"crypto/tls"
	"crypto/x509"
	"fmt"
	"os"

	"shop/pgoutbox/apis"

	"github.com/IBM/sarama"
)

// KafkaPublisher represent event publisher with Kafka broker.
type KafkaPublisher struct {
	producer sarama.SyncProducer
}

// NewKafka connects a producer to the broker and returns the publisher.
func NewKafka(cfg apis.KafkaCfg, address string) (*KafkaPublisher, error) {
	saramaCfg, err := newSaramaConfig(cfg)
	if err != nil {
		return nil, err
	}

	producer, err := sarama.NewSyncProducer([]string{address}, saramaCfg)
	if err != nil {
		return nil, fmt.Errorf("new sync producer: %w", err)
	}

	return &KafkaPublisher{producer: producer}, nil
}

// newSaramaConfig is the producer configuration: the record key decides the
// partition, and every in-sync replica has to have the record before a row counts
// as published.
func newSaramaConfig(cfg apis.KafkaCfg) (*sarama.Config, error) {
	saramaCfg := sarama.NewConfig()
	// The record key is the row's msg_key, so hashing it keeps every message for
	// one entity on one partition and therefore in order. A NULL msg_key becomes a
	// zero-length key: still a key, so a compacted topic can compact it.
	saramaCfg.Producer.Partitioner = sarama.NewHashPartitioner
	saramaCfg.Producer.RequiredAcks = sarama.WaitForAll
	saramaCfg.Producer.Return.Successes = true

	if cfg.EnableTLS {
		tlsCfg, err := newTLSCfg(cfg.ClientCert, cfg.ClientKey, cfg.CACert)
		if err != nil {
			return nil, fmt.Errorf("new TLS config: %w", err)
		}

		saramaCfg.Net.TLS.Enable = true
		saramaCfg.Net.TLS.Config = tlsCfg
	}

	return saramaCfg, nil
}

// Publish sends the row to its topic as a record keyed by msg_key.
func (p *KafkaPublisher) Publish(_ context.Context, msg apis.Event) error {
	if _, _, err := p.producer.SendMessage(producerMessage(msg)); err != nil {
		return fmt.Errorf("send message: %w", err)
	}

	return nil
}

// producerMessage is one outbox row as a Kafka record: the topic and the payload
// verbatim, keyed by msg_key. A NULL payload is a tombstone — Value stays nil so
// the record carries a null value, which is what compaction forgets the key on —
// while an empty payload is a zero-length value and stays an ordinary record. The
// key is always written, tombstone included: a delete without a key deletes
// nothing.
//
// The nil has to be the interface itself, not a zero-length encoder: sarama keeps
// ProducerMessage.Value as the record value only when it can encode it to nil
// (produce_set.go, Record{Value: val}), and a nil record value is what it writes
// as a null (-1) rather than a length (real_encoder.go, putVarintBytes).
func producerMessage(msg apis.Event) *sarama.ProducerMessage {
	record := &sarama.ProducerMessage{
		Topic: msg.Topic,
		Key:   sarama.ByteEncoder(msg.Key),
		Value: sarama.ByteEncoder(msg.Value),
	}

	if msg.NullPayload {
		record.Value = nil
	}

	return record
}

// Close connection close.
func (p *KafkaPublisher) Close() error {
	return p.producer.Close()
}

func newTLSCfg(certFile, keyFile, caCert string) (*tls.Config, error) {
	cert, err := tls.LoadX509KeyPair(certFile, keyFile)
	if err != nil {
		return nil, fmt.Errorf("load x509 key pair: %w", err)
	}

	cfg := &tls.Config{
		Certificates: []tls.Certificate{cert},
		MinVersion:   tls.VersionTLS12,
	}

	ca, err := os.ReadFile(caCert)
	if err != nil {
		return nil, fmt.Errorf("read file: %w", err)
	}

	caCertPool := x509.NewCertPool()
	caCertPool.AppendCertsFromPEM(ca)

	cfg.RootCAs = caCertPool

	return cfg, nil
}
