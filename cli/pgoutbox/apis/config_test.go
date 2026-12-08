package apis

import (
	"os"
	"path/filepath"
	"testing"

	"github.com/stretchr/testify/assert"
	"github.com/stretchr/testify/require"
)

func TestInitConfig(t *testing.T) {
	tests := []struct {
		name    string
		yaml    string
		wantErr string
	}{
		{
			name: "kafka",
			yaml: `database: {dsn: postgres://localhost:5432/shopping}
listener: {slot: pgoutbox, publication: pgoutbox, table: outbox}
publisher: {type: kafka, address: localhost:9092}
logger: {level: debug}`,
		},
		{
			name: "nats",
			yaml: `database: {dsn: postgres://localhost:5432/shopping}
listener: {slot: pgoutbox, publication: pgoutbox, table: outbox}
publisher: {type: nats, address: localhost:4222}`,
		},
		{
			name: "rabbitmq",
			yaml: `database: {dsn: postgres://localhost:5432/shopping}
listener: {slot: pgoutbox, publication: pgoutbox, table: outbox}
publisher: {type: rabbitmq, address: amqp://localhost:5672/, rabbitmq: {exchange: outbox}}`,
		},
		{
			name: "no dsn",
			yaml: `listener: {slot: pgoutbox, publication: pgoutbox, table: outbox}
publisher: {type: kafka, address: localhost:9092}`,
			wantErr: "database.dsn is required",
		},
		{
			name: "no slot",
			yaml: `database: {dsn: postgres://localhost:5432/shopping}
listener: {publication: pgoutbox, table: outbox}
publisher: {type: kafka, address: localhost:9092}`,
			wantErr: "listener.slot is required",
		},
		{
			name: "no publication",
			yaml: `database: {dsn: postgres://localhost:5432/shopping}
listener: {slot: pgoutbox, table: outbox}
publisher: {type: kafka, address: localhost:9092}`,
			wantErr: "listener.publication is required",
		},
		{
			name: "no table",
			yaml: `database: {dsn: postgres://localhost:5432/shopping}
listener: {slot: pgoutbox, publication: pgoutbox}
publisher: {type: kafka, address: localhost:9092}`,
			wantErr: "listener.table is required",
		},
		{
			name: "no address",
			yaml: `database: {dsn: postgres://localhost:5432/shopping}
listener: {slot: pgoutbox, publication: pgoutbox, table: outbox}
publisher: {type: kafka}`,
			wantErr: "publisher.address is required",
		},
		{
			name: "unknown broker",
			yaml: `database: {dsn: postgres://localhost:5432/shopping}
listener: {slot: pgoutbox, publication: pgoutbox, table: outbox}
publisher: {type: google_pubsub, address: pubsub.googleapis.com}`,
			wantErr: `publisher.type "google_pubsub" is not one of kafka, nats, rabbitmq`,
		},
		{
			name: "rabbitmq without exchange",
			yaml: `database: {dsn: postgres://localhost:5432/shopping}
listener: {slot: pgoutbox, publication: pgoutbox, table: outbox}
publisher: {type: rabbitmq, address: amqp://localhost:5672/}`,
			wantErr: "publisher.rabbitmq.exchange is required",
		},
		{
			name: "kafka TLS without certificates",
			yaml: `database: {dsn: postgres://localhost:5432/shopping}
listener: {slot: pgoutbox, publication: pgoutbox, table: outbox}
publisher: {type: kafka, address: localhost:9092, kafka: {enableTLS: true}}`,
			wantErr: "clientCert, clientKey and caCert are required when enableTLS is true",
		},
		{
			name: "unknown logger level",
			yaml: `database: {dsn: postgres://localhost:5432/shopping}
listener: {slot: pgoutbox, publication: pgoutbox, table: outbox}
publisher: {type: kafka, address: localhost:9092}
logger: {level: verbose}`,
			wantErr: `logger.level "verbose" is not one of debug, info, warn, error`,
		},
		{
			name: "unknown key",
			yaml: `database: {dsn: postgres://localhost:5432/shopping, host: db-0}
listener: {slot: pgoutbox, publication: pgoutbox, table: outbox}
publisher: {type: kafka, address: localhost:9092}`,
			wantErr: "field host not found in type apis.DatabaseCfg",
		},
	}

	for _, tt := range tests {
		t.Run(tt.name, func(t *testing.T) {
			path := filepath.Join(t.TempDir(), "pgoutbox.yaml")
			require.NoError(t, os.WriteFile(path, []byte(tt.yaml), 0o600))

			cfg, err := InitConfig(path)
			if tt.wantErr != "" {
				require.Error(t, err)
				assert.Contains(t, err.Error(), tt.wantErr)

				return
			}

			require.NoError(t, err)
			assert.Equal(t, "outbox", cfg.Listener.Table)
			assert.NotEmpty(t, cfg.Database.DSN)
		})
	}
}

func TestInitConfigTextLogger(t *testing.T) {
	path := filepath.Join(t.TempDir(), "pgoutbox.yaml")
	yaml := `database: {dsn: postgres://localhost:5432/shopping}
listener: {slot: pgoutbox, publication: pgoutbox, table: outbox}
publisher: {type: kafka, address: localhost:9092}
logger: {level: warn, fmt: text}`
	require.NoError(t, os.WriteFile(path, []byte(yaml), 0o600))

	cfg, err := InitConfig(path)
	require.NoError(t, err)

	assert.Equal(t, "text", cfg.Logger.Fmt)
	assert.Equal(t, LoggerLevelWarn, cfg.Logger.Level)
}

func TestLoggerLevelValid(t *testing.T) {
	for _, level := range []LoggerLevel{"", LoggerLevelDebug, LoggerLevelInfo, LoggerLevelWarn, LoggerLevelError} {
		assert.True(t, level.valid(), level)
	}

	assert.False(t, LoggerLevel("verbose").valid())
}
