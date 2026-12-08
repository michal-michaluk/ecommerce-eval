# D-40 — aggregate snapshots reach the brokers through a transactional outbox read by CDC

**Status:** accepted, **supersedes** the first increment of this record (a polling relay over the same table)
**Evidence:** `docs/poc/outbox-kafka/report.md` (§P4, §P6), `architecture.md`, `contracts.md`

## Context

The services publish each `DomainEvent` and — per `integration-events.md` — each aggregate snapshot
through Spring's in-process `ApplicationEventMulticaster`. Nothing leaves the process. The operator's
requirement is not just "leave the process": the message must be a *designed document* (`topic`, key =
aggregate id, `payload`), the write must be one transaction, and the transport must reach Kafka, NATS
and RabbitMQ without the service holding a broker client.

## Decision

1. **The service writes an outbox row in the same transaction as the business write.** One row per
   changed save: `topic` = the aggregate's topic, `msg_key` = the aggregate id, `payload` = the
   `*Message` JSON. `payload IS NULL` is a **tombstone**.
2. **The service deletes the row immediately, in the same transaction.** The row is a write-ahead
   intent, not storage: logical decoding carries both the `INSERT` and the `DELETE`, so a reader sees
   the insert even though no row ever exists after commit. Measured: `INSERT`+`DELETE` in one
   transaction → record on the topic, table empty.
3. **A sidecar reads the table through PostgreSQL logical replication**, not by polling.
   `cli/pgoutbox` — a vendored `kubeops/pgoutbox` fork (Apache-2.0, pinned `2c129da4`), reshaped so
   the topic comes from the row's `topic` column and the record key from `msg_key`. One process per
   service database, one replication slot. The publication is created by the deployment glue
   (`deploy/pgoutbox/pgoutbox.sh`, `ensure_publication`), not by the sidecar: the sidecar only checks
   that the one it is configured with exists, and refuses to start otherwise.
4. **The service holds no broker client.** No `spring-kafka`, no `spring.kafka.*`, no broker address.
   Shopping keeps D39's letter; it gains a table and a sidecar, not a broker dependency.
5. **One topic per aggregate, compacted:** `fulfillment-process`, `parcel`, `basket`, and `offer`
   once catalog's aggregate is on a branch.

## Why CDC and not the polling relay of the first increment

| | polling relay (`published_at`) | CDC (this decision) |
|---|---|---|
| transaction | row committed, published later | row is a write-ahead intent, deleted in the same commit |
| `published_at` / `attempts` / `last_error` | needed as ack and retry state | **redundant** — the slot's LSN is the ack |
| table growth | unbounded, needs retention | zero: the table is empty after every commit |
| tombstone | impossible (`payload NOT NULL`, nil becomes `{}`) | native: `NULL` → Kafka null value |
| failure mode | retries forever in the table | publish error stops the process; the slot replays on restart |

The first increment was proven and then replaced: the operator's requirement ("read by replication",
"the service decides retention", "tombstone = null") cannot be expressed by a poller.

## Why a vendored fork and not an off-the-shelf product

- `postgres_cdc` in **Redpanda Connect** satisfies this contract in configuration, but it is a
  **Redpanda Community Licence** enterprise component — it hard-fails without a paid key. Budget was
  not the constraint; the operator's requirement was open source.
- **Debezium Server** is the lowest-risk engine on capability (outbox event router, three sinks,
  Apache-2.0) but is JVM, which the operator excluded.
- No Go or Rust product does logical replication → Kafka **and** NATS **and** RabbitMQ as a
  maintained, permissive option (Conduit has no NATS/AMQP connector; Rust has no CDC source at all).
- Therefore: adopt the fork, pin the commit, and **own only the delta** — topic from a column, key
  from a column, raw payload bytes, tombstones, INSERT-only. The replication protocol, the LSN
  bookkeeping, the slot/publication lifecycle and the three publishers stay vendor code.

Two inherited defects were found and fixed while adapting it: the keepalive branch wrote
`ServerWALEnd` into the stored LSN (the standby status could confirm WAL never sent to a broker —
a silent loss window), and acks were sent per frame instead of at the commit boundary.

## Consequences

- A broker outage no longer delays a REST request; the slot simply holds WAL. The risk moves to the
  **primary**: a wedged consumer grows `pg_wal` on disk. Alert on the slot, not on a table.
- Deleting the row in the transaction means the outbox can no longer dedupe by "the last payload for
  this key". What prevents a repeat is the write-changed gate in the persistence adapters; compaction
  absorbs an accidental duplicate (at-least-once is visible: a replay after an unacked shutdown
  produced two byte-identical records).
- The `outbox` table carries only what a reader needs — `topic`, `msg_key`, `payload`, `headers`,
  `created_at`. The relay's `published_at`, `attempts`, `last_error` and the two indexes that served a
  poller are dropped (`0019`/`0008`): with the row deleted in the same transaction there is nothing to
  write them on and no reader for either index.
- `headers` is decoded but not published; NATS and RabbitMQ have no tombstone concept, so a null
  payload becomes an empty body plus a header marking the delete.
- One more deployment unit per service, built outside Jib.

## Follow-ups

1. `offer` topic + `OfferMessage`: catalog's `OfferEditor` lives on `feat/catalog-service`.
2. Alert on replication lag; `max_slot_wal_keep_size` as a backstop.
3. NATS and RabbitMQ publishers are adapted but have no service using them yet — the first team that
   needs either gets an untested-by-us path; run its gate before relying on it.
