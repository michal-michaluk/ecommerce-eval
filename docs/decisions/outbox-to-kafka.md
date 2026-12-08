# D-40 — aggregate snapshots reach Kafka through a transactional outbox and an out-of-process relay

**Status:** accepted · **Supersedes part of:** D39 (shopping's "no messaging")
**Evidence:** `docs/poc/outbox-kafka/report.md`, `architecture.md`, `contracts.md`

## Context

The services publish each `DomainEvent` and — per `integration-events.md` — each aggregate snapshot
through Spring's in-process `ApplicationEventMulticaster`. Nothing leaves the process, so no other
service can react and no read model outside the service can be built.

The rule already demanded the snapshot publication (`event.snapshot-published`,
`integration.publish-only-on-change`); the implementation lagged it. Measured before this change: 18
domain-event records published in-process, zero snapshots published, zero brokers touched
(`git grep publishEvent` on the branch).

## Decision

1. **The service writes an `outbox` row in the same transaction as the business write.** One row per
   *changed* save: `topic` = the aggregate's topic, `msg_key` = the aggregate id, `payload` = the
   `*Message` JSON. The table is the shape `github.com/shani8615/go-outbox` expects and is owned by
   Liquibase, never by the relay.
2. **A relay outside the service publishes and marks.** `relay/` — one Go binary, `FROM scratch`,
   one Deployment per service, exactly one replica. It declares each topic `cleanup.policy=compact`,
   produces with `key = msg_key`, then sets `published_at`. `StopOnError` keeps insert order.
   The outbox insert is **idempotent per key**: a payload byte-identical to the latest row for the
   same `(topic, msg_key)` inserts nothing, because "the aggregate changed" and "the record changed"
   are different predicates and only the second one belongs on a compacted topic.
3. **The service holds no Kafka client.** No `spring-kafka`, no `spring.kafka.*`, no broker address.
   Shopping keeps D39's letter; what it gains is a table and a relay, not a broker dependency.
4. **One topic per aggregate, compacted:** `fulfillment-process` (order processing), `parcel`,
   `basket`, and `offer` once catalog's aggregate is on a branch.

## Why this and not the alternatives

| Option | Killed by |
|---|---|
| Spring Modulith event registry | not CDC and not XA (operator condition); `event_publication` is per-listener rows, and `@ApplicationModuleListener` is after-commit async, which `integration-events.md` forbids |
| Debezium outbox router | rejected by the operator; also a Connect runtime + replication slot per service |
| in-house relay (`@Scheduled` + JDBC) | rejected by the operator |
| `go-outbox` embedded in the service | impossible — Go only, no Java artifact on Maven Central |

`go-outbox` is a polling relay, not CDC: it satisfies "one transaction over business row + intent"
without CDC and without a distributed transaction.

## Consequences

- A broker outage no longer fails a REST call; it delays a snapshot. Proven: 2 rows survive an
  outage at `attempts=1` and publish on recovery.
- A topic is a keyed table of current aggregate state, not an audit log (compaction).
- **No tombstone**: `payload BYTEA NOT NULL` in the library's schema means a deletion cannot be
  expressed as a Kafka delete; it publishes a state value.
- **No prune, no DLQ, no backoff**: published rows accumulate; a poison row parks with `attempts`
  rising and `last_error` set. Retention and an alert are follow-ups, not solved here.
- **One more deployment unit per service**, built outside Jib (`relay/scripts/relay.sh`).
- A 12-day-old single-author dependency pinned at `v0.1.1`. The relay around it is ours, so removal
  is a contained change.

## Follow-ups

1. `offer` topic + `OfferMessage`: catalog's `OfferEditor` lives on `feat/catalog-service`, not on the
   branch this landed on.
2. Retention job for `published_at` rows; alert on `max(attempts)`.
3. A consumer increment: nothing listens yet (explicitly out of scope).
4. Catalog's `offer` and any other service: reuse `relay/` unchanged — add a topic to that service's
   config and a `KafkaIntegration` to the slice.
