# Provenance

`cli/pgoutbox` is a vendored copy of a fork of the `wal-listener` project,
reshaped to this repo's outbox contract.

| | |
| --- | --- |
| Upstream original | `ihippik/wal-listener` (Apache-2.0) |
| Forked and vendored as | `github.com/kubeops/pgoutbox` (`kubeops.dev/pgoutbox`) |
| Commit | `2c129da4b6e8be9b47324b4e291f6b28662d3eee` |
| Commit date | 2026-10-30 — "Restrict the publication to the filtered tables (#38)" |
| Vendored on | 2026-12-08 |
| License | Apache-2.0, see [LICENSE](LICENSE) |
| Local module path | `shop/pgoutbox` (was `kubeops.dev/pgoutbox`) |

The source of the copy is a pristine clone of the fork at that commit; no other
revision was consulted.

## Why the copy was reshaped

Upstream is a general WAL listener: it routes per **table** (subject built from
schema and table name, with an optional `topicsMap`) and publishes a JSON
document describing the change — the whole `Event` struct, with no record key.
Our services use the transactional outbox pattern instead: one `outbox` table per
service database, whose rows already carry the destination topic, the record key
and the payload bytes. So the message path had to become "one row in, exactly that
topic/key/value out", and everything unrelated to that was dropped rather than
carried.

## The message path, before and after

| | upstream | here |
| --- | --- | --- |
| event model | `Event{ID, Schema, Table, Action, Data, DataOld, EventTime}` | `Event{Topic, Key, Value, NullPayload}` |
| topic | `Event.SubjectName(cfg)`: `schemas.<schema>.tables.<table>`, remapped by `listener.topicsMap`, prefixed by `publisher.topicPrefix` | the row's `topic` column, verbatim |
| key | none | the row's `msg_key` column |
| value | `json.Marshal(Event)` — schema, table, action, all columns as a map | the row's `payload` bytes; SQL `NULL` is a Kafka tombstone |
| publisher interface | `Publish(ctx, topic string, event *apis.Event) error` | `Publish(ctx, msg apis.Event) error` |
| which changes publish | every action kept by `listener.filter.tables` | `INSERT` only |
| Kafka | `NewRandomPartitioner`, no key | `Key` set, `NewHashPartitioner`, `RequiredAcks = WaitForAll` |
| NATS | subject only | subject = topic, `msg_key` header |
| RabbitMQ | routing key only | routing key = topic, `msg_key` header |

`bytea` is not decoded upstream at all (the OID falls through as text). Here the
text form `pgoutput` sends — the hex literal `\x…` — is decoded to the raw bytes,
so the published value is byte-identical to what the service wrote. A NULL payload
is carried as its own signal rather than as zero bytes, so the publisher can send
the tombstone Kafka needs; NATS and RabbitMQ get an empty body plus a
`payload_null` header.

## Removed

Deleted, not carried, because nothing in the contract needs them:

- `internal/publisher/pubsub.go`, `pubsub_connection.go` — Google Pub/Sub, plus the
  `cloud.google.com/go/pubsub` and `google.golang.org/grpc` dependency trees.
- `internal/telemetry/` (`telemetry.go`, `metrics/`) — OpenTelemetry/Prometheus
  metrics: the `monitor` interface the listener, the WAL and the parser carried,
  the `/metrics` endpoint, and the `prometheus`/`otel` dependencies. Publishing is
  logged instead.
- `internal/pgpool/` — pgpool-II primary discovery. The DSN now has to name the
  primary; the `pg_is_in_recovery()` check on every connection attempt stays.
- The Kubernetes probe server (`listener.serverPort`, `/healthz`, `/ready`).
  Liveness/readiness is the operator's decision, not a listener feature.
- `listener.filter.tables` and `listener.topicsMap` — there is one table and the
  topic is in the row, so both are gone. Publication management
  (`EnsurePublication`, which dropped and recreated the publication on every
  start) and `configureReplicaIdentityToFull` went with them: DDL belongs to the
  service's migration, and only `INSERT`s are published so `REPLICA IDENTITY` can
  stay `DEFAULT`.
- `listener.failover` / `CreateFailoverSlot` — a knob outside the contract.
- Viper and `go-playground/validator` config loading, `urfave/cli`, and the
  AppsCode build harness (`Makefile`, `hack/`, `docker/`, `Dockerfile.in`,
  `Dockerfile.dbg`, `Dockerfile.ubi`, `.github/`, `DCO`, `CLAUDE.md`, `.lgtm`,
  `docs/`, `wal-listener.png`). Config is plain YAML read strictly; the command
  line is one `-config` flag, and the file is mounted from a Secret because it
  carries the DSN.
- `vendor/` (41 MB, 106 modules, includes the Pub/Sub and OTel trees). `go.mod` and
  `go.sum` pin the versions the upstream commit vendors, so the code is the
  reviewed code without the checked-in copies.
- `apis/config_test.go`, `cmd/pgoutbox/init_test.go`, `internal/publisher/nats_test.go`,
  `internal/listener/listener_test.go` and its gomock files — they test the parts
  that changed or are gone. Replaced by:
  - `internal/listener/transaction/events_test.go` — the outbox contract.
  - `internal/listener/listener_test.go` — raw `pgoutput` bytes to a fake
    publisher, including the acknowledgement boundary.
  - `internal/listener/repository_test.go` — the preflight, against scripted query
    answers.
  - `internal/publisher/publisher_test.go` — Kafka key/partitioner/acks, NATS
    subject and header, RabbitMQ header.
  - `internal/listener/transaction/parser_test.go` and `wal_test.go` — kept, ported
    to the new API.
  - `apis/config_test.go` — rewritten for the new keys.

## Kept as upstream wrote it

- `LICENSE`
- `internal/util/signal.go`
- `internal/listener/transaction/parser.go` (only the `WAL` constructor it calls
  changed)
- the pgoutput decoding model in `internal/listener/transaction/data.go`, the
  connection/replication wrapper in `cmd/pgoutbox/init.go`, and the LSN, heartbeat,
  ack and failover-detection logic in `internal/listener/listener.go` — including
  the comments that record why the standby status writes are serialized and why
  the commit is only acknowledged after the publish.

## Changes beyond the message path

- **Preflight instead of publication management.** Upstream rebuilt the publication
  from `listener.filter.tables` on every start and set `REPLICA IDENTITY FULL` on
  every filtered table. Here the publication is proved to exist and to cover the
  table, and nothing is written except the replication slot.
- **The table is one relation, not a bare name.** The preflight resolves
  `listener.table` through `pg_class`/`pg_namespace` and returns
  `schema.table`; the row filter compares that, so an `outbox` table in another
  schema with the same name is not published.
- **Only a committed, published transaction is acknowledged.** Upstream sent a
  standby status update for every `XLogData` frame. Here the LSN is acknowledged
  once per transaction, at its commit frame and after the broker took every
  message, so `confirmed_flush_lsn` cannot run past a row that was not published.
- **A keepalive no longer moves the acknowledged LSN.** Upstream assigned the
  server's WAL end to the stored LSN on every keepalive, and the heartbeat then
  reported that value to the server — confirming WAL that had never been sent to
  the broker. The keepalive now only logs the WAL end and answers the status
  request with the last published position.
- **Two small fixes** (see the last section): a column that cannot be decoded
  stops the stream instead of being published as empty, and a JSONB value no
  longer panics on an empty `src`.

## Small fixes inherited from reading the fork

- `Column.AssertValue` now returns the parse error instead of logging it and
  storing a zero value, so an undecodable column cannot be published as if it were
  empty.
- The JSONB branch indexed `src[0]` without a length check; an empty value would
  have panicked mid-stream.
- `publisher.NewProducer` enables `MinVersion: tls.VersionTLS12` on the Kafka TLS
  config.