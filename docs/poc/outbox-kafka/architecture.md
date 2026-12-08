# Outbox → Kafka — architecture (P5)

## One sentence

Each service writes one outbox row per changed aggregate save inside the business transaction; a
per-service Go relay polls that table, publishes to a topic it declares compacted, and marks the
row — **the service itself owns no Kafka dependency**.

## Moving parts

| Unit | Language | Owns | Runs |
|---|---|---|---|
| service (catalog / fulfillment / shopping) | Java 25, Spring Boot 4 | the business write, the `outbox` row, the `*Message` shape | existing Deployment |
| `outbox` table | PostgreSQL, Liquibase | the durable publication intent | inside the service's database |
| `outbox-relay` | Go, `github.com/shani8615/go-outbox` v0.1.1 + `franz-go` | claim → publish → mark, topic declaration, message key | one Deployment per service, `FROM scratch`, static binary |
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
                              │
                        ── commit ──
                              │
        outbox-relay: SELECT … FOR UPDATE SKIP LOCKED ORDER BY id
                      produce(topic, key = msg_key, value = payload)
                      UPDATE outbox SET published_at = now()
```

## Why this shape

| Property | What it buys | Proof |
|---|---|---|
| one transaction over business row + intent | no lost snapshot when the broker is down, no 5xx because Kafka is slow | E1 R-d; E2 |
| polling relay, not CDC | no replication slot, no Kafka Connect, each service green on its own | E1 (whole run) |
| key = aggregate id, topic per aggregate | compaction keeps the last snapshot per aggregate — a topic is a keyed table of current state | E1 R-a/R-c |
| topics declared in the relay's config | one place per service, no hand-created topics | E1 R-b (`DYNAMIC_TOPIC_CONFIG`, `cleanup.policy=compact`) |
| the service has no broker address | shopping keeps D39; catalog/fulfillment lose nothing | `services/shopping/AGENTS.md:5-7` |

## Accepted trade-offs

- **No tombstone** (C1): a deleted aggregate publishes a state value, never a Kafka delete.
- **No prune, no DLQ, no backoff** (C3): `published_at` rows accumulate; a poison row parks with
  `attempts` rising. Mitigation is a `DELETE FROM outbox WHERE published_at < now() - interval` job,
  out of POC scope.
- **One more deployment unit per service** (C4), built outside Jib.
- **A 12-day-old, single-author dependency** pinned at `v0.1.1` (C5). The relay around it is ours,
  so replacing the library is a contained change.

## Limits carried forward

- R2/R6 are proven only for the aggregates implemented here; `offer` needs catalog's aggregate,
  which lives on `feat/catalog-service`.
- The library's ordering guarantee is per relay instance; run exactly one replica per service.
