package main

import (
	"os"
	"testing"
)

func TestLoadConfigKeepsDeclaredTopics(t *testing.T) {
	cfg, err := loadConfig("config/fulfillment.yaml")
	if err != nil {
		t.Fatalf("loadConfig: %v", err)
	}
	if cfg.Brokers != "catalog-kafka.catalog.svc.cluster.local:9092" || cfg.Table != "outbox" ||
		cfg.Batch != 100 || cfg.Interval != duration(1e9) {
		t.Fatalf("unexpected config: %+v", cfg)
	}
	if len(cfg.Topics) != 2 || cfg.Topics[0].Name != "fulfillment-process" || cfg.Topics[1].Name != "parcel" {
		t.Fatalf("unexpected topics: %+v", cfg.Topics)
	}
	for _, topic := range cfg.Topics {
		if topic.Partitions != 1 || topic.Cleanup != "compact" {
			t.Fatalf("topic %s must be one compacted partition: %+v", topic.Name, topic)
		}
	}
}

func TestLoadConfigRejectsUnknownKey(t *testing.T) {
	path := t.TempDir() + "/bad.yaml"
	if err := os.WriteFile(path, []byte("brokers: kafka:9092\ntopics: [{name: basket}]\nbatchh: 10\n"), 0o600); err != nil {
		t.Fatal(err)
	}
	if _, err := loadConfig(path); err == nil {
		t.Fatal("a misspelled key must be rejected, not silently defaulted")
	}
}

func TestPostgresDSNFromSecretEnv(t *testing.T) {
	t.Setenv("JDBC_URL", "jdbc:postgresql://postgresql.catalog.svc.cluster.local:5432/shopping")
	t.Setenv("DB_USER", "shopping")
	t.Setenv("DB_PASSWORD", "shopping")
	dsn, err := config{}.postgresDSN()
	if err != nil {
		t.Fatalf("postgresDSN: %v", err)
	}
	want := "postgres://shopping:shopping@postgresql.catalog.svc.cluster.local:5432/shopping?sslmode=disable"
	if dsn != want {
		t.Fatalf("dsn=%s want=%s", dsn, want)
	}
}

func TestPostgresDSNPrefersSecretOverConfig(t *testing.T) {
	t.Setenv("JDBC_URL", "jdbc:postgresql://postgresql:5432/catalog")
	t.Setenv("DB_USER", "")
	t.Setenv("DB_PASSWORD", "")
	dsn, err := config{DSN: "postgres://stale/from-config"}.postgresDSN()
	if err != nil {
		t.Fatalf("postgresDSN: %v", err)
	}
	if dsn != "postgres://postgresql:5432/catalog?sslmode=disable" {
		t.Fatalf("the secret must win over the config dsn, got %s", dsn)
	}
}

func TestPostgresDSNFallsBackToConfigDSN(t *testing.T) {
	t.Setenv("JDBC_URL", "")
	dsn, err := config{DSN: "postgres://dev@localhost:5432/shopping"}.postgresDSN()
	if err != nil {
		t.Fatalf("postgresDSN: %v", err)
	}
	if dsn != "postgres://dev@localhost:5432/shopping" {
		t.Fatalf("dsn=%s", dsn)
	}
	if _, err := (config{}).postgresDSN(); err == nil {
		t.Fatal("no secret env and no config dsn must be an error, never a default")
	}
}

func TestJdbcToDSNKeepsExplicitSSLModeAndRejectsOtherSchemes(t *testing.T) {
	t.Setenv("DB_USER", "")
	t.Setenv("DB_PASSWORD", "")
	dsn, err := jdbcToDSN("jdbc:postgresql://postgres:5432/catalog?sslmode=verify-full")
	if err != nil {
		t.Fatalf("jdbcToDSN: %v", err)
	}
	if dsn != "postgres://postgres:5432/catalog?sslmode=verify-full" {
		t.Fatalf("explicit sslmode must survive, got %s", dsn)
	}
	if _, err := jdbcToDSN("jdbc:mysql://postgres:3306/catalog"); err == nil {
		t.Fatal("a non-postgresql JDBC URL must be rejected")
	}
}
