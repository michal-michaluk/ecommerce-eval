package apis

import (
	"bytes"
	"errors"
	"fmt"
	"os"

	"gopkg.in/yaml.v3"
)

// PublisherType names the broker the outbox rows are published to.
type PublisherType string

const (
	PublisherTypeKafka    PublisherType = "kafka"
	PublisherTypeNats     PublisherType = "nats"
	PublisherTypeRabbitMQ PublisherType = "rabbitmq"
)

// Config is one service database's outbox listener.
type Config struct {
	Database  DatabaseCfg  `yaml:"database"`
	Listener  ListenerCfg  `yaml:"listener"`
	Publisher PublisherCfg `yaml:"publisher"`
	Logger    Logger       `yaml:"logger"`
}

// DatabaseCfg addresses the PostgreSQL primary holding the outbox table. A
// pooler cannot carry logical replication, so DSN has to name the primary.
type DatabaseCfg struct {
	DSN string `yaml:"dsn"`
}

// ListenerCfg is the Postgres side of the outbox contract.
type ListenerCfg struct {
	Slot        string `yaml:"slot"`
	Publication string `yaml:"publication"`
	Table       string `yaml:"table"`
}

// PublisherCfg holds the broker address and one section per broker type. Only
// the section of the selected type is read.
type PublisherCfg struct {
	Type     PublisherType `yaml:"type"`
	Address  string        `yaml:"address"`
	Kafka    KafkaCfg      `yaml:"kafka"`
	NATS     NATSCfg       `yaml:"nats"`
	RabbitMQ RabbitMQCfg   `yaml:"rabbitmq"`
}

// KafkaCfg is the Kafka-only part of the publisher config.
type KafkaCfg struct {
	EnableTLS  bool   `yaml:"enableTLS"`
	ClientCert string `yaml:"clientCert"`
	ClientKey  string `yaml:"clientKey"`
	CACert     string `yaml:"caCert"`
}

// NATSCfg is the NATS-only part of the publisher config.
type NATSCfg struct {
	// Creds is an optional .creds file; empty connects without credentials.
	Creds string `yaml:"creds"`
}

// RabbitMQCfg is the RabbitMQ-only part of the publisher config.
type RabbitMQCfg struct {
	Exchange string `yaml:"exchange"`
}

// InitConfig loads the config at path and refuses an incomplete one.
func InitConfig(path string) (*Config, error) {
	raw, err := os.ReadFile(path)
	if err != nil {
		return nil, err
	}

	var cfg Config

	dec := yaml.NewDecoder(bytes.NewReader(raw))
	dec.KnownFields(true)

	if err := dec.Decode(&cfg); err != nil {
		return nil, fmt.Errorf("parse %s: %w", path, err)
	}

	if err := cfg.Validate(); err != nil {
		return nil, fmt.Errorf("%s: %w", path, err)
	}

	return &cfg, nil
}

// Validate names the key that is missing or wrong, so a half-configured
// listener fails at startup instead of publishing nothing.
func (c Config) Validate() error {
	switch {
	case c.Database.DSN == "":
		return errors.New("database.dsn is required")
	case c.Listener.Slot == "":
		return errors.New("listener.slot is required")
	case c.Listener.Publication == "":
		return errors.New("listener.publication is required")
	case c.Listener.Table == "":
		return errors.New("listener.table is required")
	case c.Publisher.Type == "":
		return errors.New("publisher.type is required")
	case c.Publisher.Address == "":
		return errors.New("publisher.address is required")
	case !c.Logger.Level.valid():
		return fmt.Errorf("logger.level %q is not one of debug, info, warn, error", c.Logger.Level)
	}

	switch c.Publisher.Type {
	case PublisherTypeKafka:
		if c.Publisher.Kafka.EnableTLS && (c.Publisher.Kafka.ClientCert == "" ||
			c.Publisher.Kafka.ClientKey == "" || c.Publisher.Kafka.CACert == "") {
			return errors.New("publisher.kafka: clientCert, clientKey and caCert are required when enableTLS is true")
		}
	case PublisherTypeNats:
	case PublisherTypeRabbitMQ:
		if c.Publisher.RabbitMQ.Exchange == "" {
			return errors.New("publisher.rabbitmq.exchange is required")
		}
	default:
		return fmt.Errorf("publisher.type %q is not one of kafka, nats, rabbitmq", c.Publisher.Type)
	}

	return nil
}
