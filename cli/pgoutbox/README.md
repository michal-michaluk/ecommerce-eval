# pgoutbox

Publishes one service database's **outbox table** to a broker straight from
PostgreSQL's logical decoding stream (`pgoutput`), so nothing has to poll the
table. Vendored from `kubeops/pgoutbox` and reshaped to this repo's outbox
contract — see [PROVENANCE.md](PROVENANCE.md) for what changed and why, and
[README.upstream.md](README.upstream.md) for the original documentation.

This is the deployed transport: the polling relay it replaced is deleted, and the services publish
through this sidecar ([Deploy](#deploy)).

## The contract

The services write one row per message in the same transaction as the business
change:

```sql
outbox(id BIGSERIAL PRIMARY KEY, topic TEXT, msg_key TEXT, payload BYTEA,
       headers JSONB, created_at TIMESTAMPTZ, published_at TIMESTAMPTZ,
       attempts INT, last_error TEXT)
```

A row becomes exactly one broker message, and only on `INSERT`:

| row column | broker message |
| --- | --- |
| `topic` | the topic / subject / routing key |
| `msg_key` | the record key (Kafka) or the `msg_key` header (NATS, RabbitMQ) |
| `payload` | the value, byte for byte — a SQL `NULL` becomes a Kafka tombstone |

`UPDATE` and `DELETE` on the table are ignored: a change to a stored row is not a
new message, and the retention job that clears published rows must not publish on
its way out. `headers` is decoded but not published; no service writes it today.

A row with an empty `topic` is rejected and logged; the rows behind it in the same
transaction are still published. A rejection is not retried: the transaction is
acknowledged once the rows that could be published were, so the rejected row stays
in the table and only the log says so. Nothing is dead-lettered.

The row is otherwise passed on unjudged, because whether a service may write an
empty payload or an empty `msg_key` is that service's schema decision (`NOT NULL`,
constraints), not the listener's. Both are published as written.

### Payload bytes

`payload` arrives through `pgoutput` as the text form of `bytea` — the hex
literal `\x7b2261223a317d` — and is decoded back to the bytes the service wrote
(`{"a":1}` here) before it is published. The value is therefore byte-identical to
the row. If the server was configured with `bytea_output = escape`, the literal
cannot be decoded unambiguously and the row is rejected rather than published as
text; `bytea_output = hex` is the default and the supported setting.

Three payload states are kept apart end to end, because a broker treats the first
and the last differently:

| row | event | Kafka record | NATS / RabbitMQ message |
| --- | --- | --- | --- |
| `payload = '…'::bytea` | bytes | value = those bytes | body = those bytes |
| `payload = ''::bytea` | zero-length value | value = zero bytes (not null) | empty body, no header |
| `payload IS NULL` | no bytes at all | **nil value — a tombstone** | empty body + `payload_null: true` |

So `INSERT INTO outbox (topic, msg_key, payload) VALUES ('fulfillment-process',
'OP-1', NULL)` deletes `OP-1` from a compacted topic, while the same row with
`''::bytea` stores an empty value under that key. The two are never collapsed: the
NULL-ness travels from the parser as its own signal, not as `len(payload) == 0`.

The `payload_null` header is this project's own convention, not a broker feature:
neither NATS nor RabbitMQ interprets it, and nothing in this repo consumes it. A
consumer that wants the delete has to read it, and a Kafka consumer gets the same
fact for free as a null value.

## Configuration

```yaml
database:
  dsn: postgres://postgres:postgres@localhost:5432/shopping?sslmode=disable
listener:
  slot: pgoutbox
  publication: pgoutbox
  table: outbox
publisher:
  type: kafka
  address: localhost:9092
  kafka: {}
  nats: {}
  rabbitmq: {}
logger:
  level: info
  fmt: json
```

Working examples: [`config/kafka.yaml`](config/kafka.yaml),
[`config/nats.yaml`](config/nats.yaml),
[`config/rabbitmq.yaml`](config/rabbitmq.yaml).

| key | meaning |
| --- | --- |
| `database.dsn` | libpq connection string (URI or `keyword=value`) of the PostgreSQL **primary** that holds the outbox table. Required. |
| `listener.slot` | logical replication slot name; created on the first start, resumed afterwards. Required. |
| `listener.publication` | publication the slot decodes from. Must already exist. Required. |
| `listener.table` | the outbox table, `outbox` in this repo. May be given as `public.outbox`; either way PostgreSQL resolves it and the schema-qualified name is what rows are matched against. Required. |
| `publisher.type` | `kafka`, `nats` or `rabbitmq`. Required. |
| `publisher.address` | broker address: `host:port` for Kafka and NATS, an `amqp://` URL for RabbitMQ. Required. |
| `publisher.kafka.enableTLS` | require mTLS to the broker; defaults to `false`. |
| `publisher.kafka.clientCert` | client certificate path; required when `enableTLS` is true. |
| `publisher.kafka.clientKey` | client key path; required when `enableTLS` is true. |
| `publisher.kafka.caCert` | CA certificate path; required when `enableTLS` is true. |
| `publisher.nats.creds` | optional `.creds` file; empty connects without credentials. |
| `publisher.rabbitmq.exchange` | exchange the rows are published to; required for `type: rabbitmq`. Declared as a durable topic exchange if missing. |
| `logger.level` | `debug`, `info` (default), `warn` or `error`. |
| `logger.fmt` | `json` (default) or `text`. |

The file is read strictly: an unknown key is an error, and so is a missing
required one. `-config` (or `PGOUTBOX_CONFIG`) selects the path,
`config/kafka.yaml` by default.

Only these intervals are fixed rather than configured: a connection and
`pg_is_in_recovery()` check every 10s, a standby status update every 10s.

### Broker mapping

- **Kafka** — `topic` → topic, `msg_key` → `ProducerMessage.Key`, `payload` →
  value. The partitioner hashes the key (`sarama.NewHashPartitioner`), so every
  message for one entity lands on one partition in order. A row with a NULL
  `msg_key` publishes a zero-length key, which hashes to one fixed partition (not
  a random one) and still compacts, unlike a null key.
  A NULL `payload` is sent as a record with `Value = nil` — a tombstone, which a
  compacted topic deletes the key on — and the key is always written with it.
  `RequiredAcks = WaitForAll`: a row counts as published only when every in-sync
  replica has it.
- **NATS** — `topic` → subject, `payload` → data, `msg_key` → the `msg_key`
  header. Publishing goes through JetStream (`PublishMsg`) so the server has
  stored the message before `Publish` returns; JetStream must be enabled and a
  stream must capture the subjects the outbox uses. NATS has no tombstone: a NULL
  payload is an empty body with the `payload_null: true` header.
- **RabbitMQ** — `topic` → routing key, `payload` → body,
  `msg_key` → the `msg_key` header, content type `application/octet-stream`. No
  tombstone either: a NULL payload is an empty body with `payload_null: true`.

## Preflight

Nothing is streamed before the cluster is proved ready. Each failure names what to
fix, because every one of them otherwise looks the same from outside: a listener
that runs and publishes nothing.

| condition | error |
| --- | --- |
| `wal_level` is not `logical` | `wal_level is "replica", not "logical": a replication slot cannot be created` |
| the publication does not exist | `publication "pgoutbox" does not exist` |
| the table does not exist | `table "outbox" does not exist` |
| the publication does not publish the table | `publication "pgoutbox" does not publish table "public.outbox"` |

The listener never creates or alters a publication or a table. DDL belongs to the
service's own migration, and the slot is the only thing created here.

A transaction is acknowledged only after every one of its messages was taken by
the broker. Publishing is therefore at-least-once: a failure stops the stream with
the transaction unacknowledged, and the restart is given that transaction again.
The heartbeat reports the same acknowledged position, never the server's WAL end,
so a keepalive cannot confirm rows that were not published.

## PostgreSQL prerequisites

- `wal_level = logical`
- `max_replication_slots >= 1` for the slot, `max_wal_senders >= 1`
- a publication covering the outbox table, e.g.
  `CREATE PUBLICATION pgoutbox FOR TABLE outbox;`
- a direct connection to the primary: a pooler implements neither the
  `replication=database` startup option nor the `CopyBoth` mode that
  `START_REPLICATION` switches the connection into, so the stream stalls behind it
- `REPLICA IDENTITY` can stay `DEFAULT`: only `INSERT`s are published, and an
  insert carries the whole row

**These are a precondition of the sandbox, not of the sidecar, and the sandbox is not in this
module's gift.** `wal_level` is not a runtime-changeable parameter: it has to be set on the server
before the instance starts, which for the local cluster means
`.agents/skills/run-apps/manifests/infra/postgres.yaml` — a path this change does **not** own. The
tree currently carries `args: [-c wal_level=logical, -c max_replication_slots=10, -c
max_wal_senders=10]` in that file (not authored here); it has to be approved as part of shipping this
transport, because without it `up` starts a sidecar whose own preflight fails with `wal_level is
"replica", not "logical"` and no slot can be created. An instance created before that line needs
`ALTER SYSTEM SET wal_level='logical'` plus a restart of the postgres process.

## Deploy

One sidecar per service database, deployed by `scripts/pgoutbox.sh`:

```sh
scripts/pgoutbox.sh <fulfillment|shopping|catalog> <build|import|up|down|status> [--purge]
```

| action | what it does |
| --- | --- |
| `build` | cross-compile `CGO_ENABLED=0 GOOS=linux GOARCH=arm64` and `podman build` from [Dockerfile](Dockerfile) — `FROM scratch`, no distro, no shell |
| `import` | `podman save \| ctr -n k8s.io images import -`, then re-point `docker.io/library/pgoutbox` at it, because kubelet pulls that name and the import only creates `localhost/pgoutbox` |
| `up` | `import`, then the replication role, the config Secret, the publication, the topics, the Deployment, and a wait for Ready |
| `down` | delete the Deployment and the Secret; `--purge` also drops the slot and the publication |
| `status` | Deployment, pods, and the lag of the replication slot (`pg_current_wal_lsn() - confirmed_flush_lsn`), never a table count: the services delete their row, so the table is empty after every commit and says nothing about the stream |

Per service, [config/<service>.yaml](config) is mounted into the pod (`__DSN__` is filled from the
service's own `*-db-*` Secret) and [config/<service>.topics](config) declares the topics, created
`cleanup.policy=compact` if missing. `catalog` is declared but not deployable: it has no outbox writer
on this branch.

Four things are done for the sidecar rather than by it, because the sidecar cannot do DDL or hold a
secret:

- **A replication role.** `pgoutbox_<service>` with `LOGIN REPLICATION` and `SELECT` on `outbox`. The
  service's own login is not given `REPLICATION`: a service process must not be able to open a
  replication connection, and the sidecar needs nothing but that one table. The password lives in the
  sidecar's Secret under `role-password`, so a second `up` reuses it instead of rotating it.
- **The config, as a Secret.** The sidecar reads a file, not the environment, and that file carries the
  DSN — a ConfigMap would leave the password readable to anything with `get configmaps`.
- **The publication.** Created (`FOR TABLE outbox`) when missing, and when it exists it must already
  publish `outbox`; it is never altered, because that DDL belongs to the service's migration.
- **The topics.** Declared in `config/<service>.topics` instead of relying on the broker's auto-create
  default, which is `cleanup.policy=delete` and keeps every snapshot instead of the last per aggregate.

Two traps the script handles, both measured:

- An unchanged pod template is not rolled out, so a rebuilt `:latest` would keep running the old
  process and an edited Secret would never be read. The template carries the image id **and the
  config's checksum**.
- `ctr images import` registers `localhost/pgoutbox` while kubelet pulls
  `docker.io/library/pgoutbox`; without re-pointing the tag the pod never starts.

There are no probes. The image is `FROM scratch`, so there is no shell for an `exec` probe and no port
for a `tcpSocket` one; process liveness is the only signal there is, and the sidecar exits non-zero on
every fatal condition (lost stream, broker rejection, undecodable WAL) so kubelet restarts it.

## Run

```sh
go run ./cmd/pgoutbox -config config/kafka.yaml
```

Quality gates:

```sh
go vet ./... && go build ./... && go test ./...
```

`.golangci.yml` pins the intended standards on top of `gofmt` (`gofumpt`,
`goimports`, `bodyclose`, `prealloc`, `unparam`); it is not part of that gate
because `golangci-lint` is not installed by default.

The tests need no database and no broker: `internal/pgtest` encodes the
`pgoutput` messages a primary sends, and a fake publisher records what the
listener hands over.
