# Outbox → Kafka — architecture (P5)

## One sentence

Each service writes one outbox row per changed aggregate save inside the business transaction and
deletes it in that same transaction; a per-service sidecar reads the table through PostgreSQL
**logical replication** and publishes it — **the service itself owns no broker dependency**, and no
row ever survives the commit.

## Moving parts

| Unit | Language | Owns | Runs |
|---|---|---|---|
| service (catalog / fulfillment / shopping) | Java 25, Spring Boot 4 | the business write, the `outbox` row, the `*Message` shape | existing Deployment |
| `outbox` table | PostgreSQL, Liquibase | the durable publication intent | inside the service's database |
| `cli/pgoutbox` (workspace submodule; this repo keeps the glue in `deploy/pgoutbox`) | Go, `kubectl`-free sidecar: vendored `kubeops/pgoutbox` (logical replication) | slot/publication, WAL decode, topic from the `topic` column, key from `msg_key`, raw `payload`, tombstones | one Deployment per service database, `FROM scratch`, static binary |
| Kafka | `apache/kafka:4.1.0` KRaft | compacted topics, one per aggregate | shop-wide cluster |

## Flow

```
REST ──▶ slice *Service ──▶ *Repository.save()
                              │  writes the row
                              │  publishes each DomainEvent  (existing, in-process)
                              ▼  publishes the aggregate snapshot (new)
                        KafkaIntegration  (@EventListener, same transaction)
                              │  SomeMessage.from(snapshot)
                              ▼
                        INSERT INTO outbox (topic, msg_key, payload)
                        DELETE FROM outbox WHERE id = <that id>      (same transaction)
                              │
                        ── commit: the table is empty, the WAL carries both ──
                              │
        cli/pgoutbox: logical decoding (pgoutput) → produce(topic, key = msg_key, value = payload)
                      NULL payload → null value (tombstone)
                      ack = standby status at the commit boundary (slot LSN)
```

## Why this shape

| Property | What it buys | Proof |
|---|---|---|
| one transaction over business row + intent | no lost snapshot when the broker is down, no 5xx because a broker is slow | E1 R-d; E2; §P6 |
| the row is deleted in that same transaction | nothing to retain, nothing to prune, no `published_at`; the WAL is the queue | §P6 live proof |
| tombstone | a removed aggregate forgets its key on a compacted topic | `valueSize: -1` in the log segment |
| logical replication, not polling and not Kafka Connect | no Connect cluster; one slot per service database; each service green on its own | §P6 |
| key = aggregate id, topic per aggregate | compaction keeps the last snapshot per aggregate — a topic is a keyed table of current state | E1 R-a/R-c |
| topics declared as code | one place per service; the sidecar refuses to start if a declared topic is missing | §P6, E1 R-b |
| the service has no broker address | shopping keeps D39; catalog/fulfillment lose nothing | `services/shopping/AGENTS.md:5-7` |

## Accepted trade-offs

- **Retention moves to the primary**: a wedged consumer grows `pg_wal` on disk instead of a table.
  Alert on `pg_replication_slots`; `max_slot_wal_keep_size` is the backstop.
- **No DLQ and no backoff**: a rejected row stops the process and the slot replays it on restart.
  At-least-once is visible as duplicates after an unacked shutdown; compaction absorbs them.
- **One more deployment unit per service** (C4), built outside Jib.
- **A vendored fork** pinned at commit `2c129da4` (Apache-2.0). We own only the delta — topic from a
  column, key from a column, raw payload, tombstone, INSERT-only — so replacing the engine is a
  contained change.

## Limits carried forward

- R2/R6 are proven only for the aggregates implemented here; `offer` needs catalog's aggregate,
  which lives on `feat/catalog-service`.
- A replication slot has one active reader: run exactly one sidecar per service database, and alert on
  its lag — a dead reader pins WAL on the primary.
