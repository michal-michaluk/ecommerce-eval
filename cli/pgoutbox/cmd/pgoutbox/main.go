/*
Copyright AppsCode Inc. and Contributors

Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at

    http://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing, software
distributed under the License is distributed on an "AS IS" BASIS,
WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
See the License for the specific language governing permissions and
limitations under the License.
*/

// Command pgoutbox publishes one service database's outbox table to a broker
// from PostgreSQL's logical decoding stream, so no polling replica is needed.
package main

import (
	"flag"
	"fmt"
	"log/slog"
	"os"
	"runtime/debug"

	"shop/pgoutbox/apis"
	"shop/pgoutbox/internal/listener"
	"shop/pgoutbox/internal/listener/transaction"
	"shop/pgoutbox/internal/util"
)

const defaultConfig = "config/kafka.yaml"

// version returns the short git hash of the build, or "unknown" outside a repo.
func version() string {
	info, ok := debug.ReadBuildInfo()
	if !ok {
		return "unknown"
	}

	for _, item := range info.Settings {
		if item.Key == "vcs.revision" && len(item.Value) > 4 {
			return item.Value[:4]
		}
	}

	return "unknown"
}

func main() {
	if err := run(); err != nil {
		slog.Error("service error", "err", err)
		os.Exit(1)
	}
}

func run() error {
	path := flag.String("config", envOr("PGOUTBOX_CONFIG", defaultConfig), "path to the config file")
	flag.Parse()

	ctx, cancel := util.SetupSignalContext()
	defer cancel()

	cfg, err := apis.InitConfig(*path)
	if err != nil {
		return fmt.Errorf("config: %w", err)
	}

	logger := apis.InitSlog(cfg.Logger, version())

	pgxConn, pgConn, err := initPgxConnections(ctx, cfg.Database.DSN, logger)
	if err != nil {
		return fmt.Errorf("pgx connection: %w", err)
	}

	pub, err := factoryPublisher(cfg.Publisher)
	if err != nil {
		return fmt.Errorf("factory publisher: %w", err)
	}

	defer func() {
		if err := pub.Close(); err != nil {
			logger.Error("close publisher failed", "err", err)
		}
	}()

	svc := listener.NewWalListener(
		cfg,
		logger,
		listener.NewRepository(pgxConn),
		newReplicationConn(pgConn),
		pub,
		transaction.NewParser(logger),
	)

	if err = svc.Process(ctx); err != nil {
		return fmt.Errorf("service process: %w", err)
	}

	return nil
}

func envOr(key, fallback string) string {
	if value := os.Getenv(key); value != "" {
		return value
	}

	return fallback
}
