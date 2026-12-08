package main

import (
	"bytes"
	"errors"
	"fmt"
	"net/url"
	"os"
	"strings"
	"time"

	"gopkg.in/yaml.v3"
)

// config is one service's relay: where its outbox lives and which topics it owns.
type config struct {
	Brokers  string        `yaml:"brokers"`
	// DSN is a development override. Deployed relays take the whole DSN from the
	// service's secret via JDBC_URL, which always wins over this key.
	DSN      string        `yaml:"dsn"`
	Table    string        `yaml:"table"`
	Batch    int           `yaml:"batch"`
	Interval duration      `yaml:"interval"`
	Topics   []topicConfig `yaml:"topics"`
}

type topicConfig struct {
	Name       string `yaml:"name"`
	Partitions int32  `yaml:"partitions"`
	Cleanup    string `yaml:"cleanup.policy"`
}

type duration time.Duration

func (d *duration) UnmarshalYAML(n *yaml.Node) error {
	var s string
	if err := n.Decode(&s); err != nil {
		return err
	}
	v, err := time.ParseDuration(s)
	if err != nil {
		return fmt.Errorf("interval: %w", err)
	}
	*d = duration(v)
	return nil
}

func loadConfig(path string) (config, error) {
	raw, err := os.ReadFile(path)
	if err != nil {
		return config{}, err
	}
	cfg := config{Table: "outbox", Batch: 100, Interval: duration(time.Second)}
	dec := yaml.NewDecoder(bytes.NewReader(raw))
	dec.KnownFields(true)
	if err := dec.Decode(&cfg); err != nil {
		return config{}, fmt.Errorf("parse %s: %w", path, err)
	}
	for i := range cfg.Topics {
		t := &cfg.Topics[i]
		if t.Name == "" {
			return config{}, fmt.Errorf("%s: topic without a name", path)
		}
		if t.Partitions <= 0 {
			t.Partitions = 1
		}
		if t.Cleanup == "" {
			t.Cleanup = "compact"
		}
	}
	switch {
	case cfg.Brokers == "":
		return config{}, fmt.Errorf("%s: brokers is required", path)
	case len(cfg.Topics) == 0:
		return config{}, fmt.Errorf("%s: at least one topic is required", path)
	case cfg.Batch <= 0:
		return config{}, fmt.Errorf("%s: batch must be positive", path)
	case cfg.Interval <= 0:
		return config{}, fmt.Errorf("%s: interval must be positive", path)
	}
	return cfg, nil
}

// postgresDSN prefers the service's own secret: JDBC_URL holds a
// jdbc:postgresql://host:port/db URL, DB_USER and DB_PASSWORD the credentials.
func (c config) postgresDSN() (string, error) {
	if raw := envOr("JDBC_URL", os.Getenv("jdbc-url")); raw != "" {
		return jdbcToDSN(raw)
	}
	if c.DSN != "" {
		return c.DSN, nil
	}
	return "", errors.New("JDBC_URL is not set and the config declares no dsn")
}

func jdbcToDSN(raw string) (string, error) {
	u, err := url.Parse(strings.TrimPrefix(raw, "jdbc:"))
	if err != nil {
		return "", fmt.Errorf("parse JDBC_URL: %w", err)
	}
	if u.Scheme != "postgresql" && u.Scheme != "postgres" {
		return "", fmt.Errorf("JDBC_URL scheme %q is not postgresql", u.Scheme)
	}
	u.Scheme = "postgres"
	user := envOr("DB_USER", os.Getenv("username"))
	pass := envOr("DB_PASSWORD", os.Getenv("password"))
	switch {
	case user == "":
	case pass == "":
		u.User = url.User(user)
	default:
		u.User = url.UserPassword(user, pass)
	}
	q := u.Query()
	if q.Get("sslmode") == "" {
		q.Set("sslmode", "disable")
		u.RawQuery = q.Encode()
	}
	return u.String(), nil
}

func envOr(k, def string) string {
	if v := os.Getenv(k); v != "" {
		return v
	}
	return def
}
