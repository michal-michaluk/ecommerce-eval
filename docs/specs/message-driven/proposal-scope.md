# Proposal — message-driven order intake (checkout → fulfillment over Kafka)

**Status:** proposal only. Nothing here is implemented; no branch exists. Every claim about today's
code is a `file:line` in this tree.
**Supersedes nothing.** It extends the transport of `docs/decisions/outbox-to-kafka.md`: snapshots keep
their outbox → CDC path, and this adds a *command* topic with a *consumer* on the other side.

## 1. Goal

Replace the synchronous REST handover between checkout and fulfillment with a designed `OrderMessage`
on Kafka, and put a `@KafkaListener` next to the existing publishers so a service finally **listens** to
another. Carry the trace across the boundary, so one trace id spans REST request → outbox row → Kafka
record → processing created.

## 2. Non-goals

- No saga, no process manager, no distributed transaction.
- No change to the basket/parcel/offer snapshot topics: they stay compacted, this topic does not.
- No Kafka consumer for the snapshot topics; the listener exists for the command stream only.
- No schema registry, no Avro; the message is a JSON record like every other one here.

## 3. Current state — what is being replaced

| Fact | Where |
|---|---|
| The port checkout calls | `shop.shopping.checkout.OrderIntake#accept(Order) → shop.shopping.order.Intake` |
| The adapter | `FulfilmentOrderIntakeClient` — `RestClient`, `POST /orders`, service bearer, `201` created / `200` duplicate, failures mapped to `FULFILMENT_UNAVAILABLE` |
| The server | `shop.fulfillment.processing.OrderIntakeController#accept` → `OrderIntakeService` → `OrderAcceptance(processingId, state, duplicate)` |
| The payload | `shop.shopping.order.Order(orderHash, placedAt, lines, delivery, payment, invoicing)`; fulfillment mirrors it as `OrderHandover` |
| Idempotency | fulfillment dedupes by `orderHash` and answers `200` with `duplicate: true` instead of creating a second processing |
| Publishing today | outbox row → CDC sidecar → compacted topic, **snapshots only**; nothing consumes anything |
| Kafka deps | `fulfillment` has `spring-kafka` and a broker address in k8s; `shopping` has **none by decision** (`services/shopping/AGENTS.md`, D39) |
| OTel | both services run the OTel java agent, OTLP gRPC → `otel-collector:4317` |

So today: two services, one synchronous HTTP call, one synchronous answer, and a trace that ends at
the socket.

## 4. Target design

### 4.1 The topic is a log, not a table

Snapshots are compacted because they are current state. An order is an **event**: every message must
survive, and a "delete" has no meaning. Therefore:

| Property | Value | Why |
|---|---|---|
| name | `order-intake` | one command stream, not one per aggregate |
| `cleanup.policy` | **`delete`** | compaction would silently keep only the last order per key |
| `retention.ms` | `604800000` (7 d) | a consumer that is down for a week is a decision, not a default |
| partitions | 1 (raise later) | per-key order is preserved trivially; key = `orderHash` |
| tombstones | never published | there is no deleted order to forget |

`pgoutbox.sh` declares topics today (`ensure_topics`); it must learn a per-topic policy instead of
creating everything compacted.

### 4.2 The message

A designed record, not a snapshot of an aggregate and not a copy of the HTTP body:

```java
record OrderMessage(String orderHash, Instant placedAt, List<Line> lines,
                    Delivery delivery, Payment payment, Invoicing invoicing,
                    String checkoutId) {
    static OrderMessage from(Order order, String checkoutId) { … }
    record Line(String productNumber, String name, int quantity) { … }
}
```

Key = `orderHash`. It is the identity fulfillment already dedupes on, so a replay lands on the same
partition and the same dedupe, and a compacted-topic key discipline is not needed here.

### 4.3 Publisher — checkout, in its own transaction

`CheckoutProcessService.ordered(...)` already runs in a transaction and calls
`baskets.archive(...)`. It gains one more statement: `outbox.append("order-intake", orderHash,
OrderMessage.from(order, checkoutId))`. The row is deleted in the same transaction as today, and the
sidecar publishes it exactly like a snapshot — the sidecar does not need to know the difference.

### 4.4 Consumer — a listener in `KafkaIntegration`

`shop.fulfillment.processing.KafkaIntegration` grows a second responsibility, and this is the asymmetry
the project must accept explicitly:

| Direction | Mechanism | Dependency |
|---|---|---|
| publish (all services) | outbox row + CDC sidecar | **no broker client** |
| consume (fulfillment) | `@KafkaListener` | `spring-kafka`, already a dependency, broker address already configured |

```java
@KafkaListener(topics = "order-intake", groupId = "fulfillment-orders")
void on(OrderMessage message) {
    orders.accept(message.handover());     // existing dedupe by orderHash stays authoritative
}
```

The listener calls the **same** `OrderIntakeService` the controller calls, so the dedupe rule, the
refusal rules and the idempotency are not re-implemented. `OrderIntakeController.POST /orders` stays as
a compatibility edge until the REST path is deleted in the same increment.

### 4.5 The reply problem — the one decision that changes the API

Today checkout gets `processingId`, `state` and `duplicate` **synchronously**. Kafka has no reply.
Two shapes:

| Option | What checkout returns | Cost |
|---|---|---|
| **A — fire-and-forget (recommended)** | the order is *handed over*; the response carries `orderHash` and a local state, not `processingId` | the checkout response contract changes; `basket-archive-publication.prove.md`'s confirmation golden changes; the order's processing id becomes observable later (`GET /orders` by hash) |
| B — request/reply over Kafka | unchanged response, waiting on `order-accepted` | a second topic (`order-accepted`), a listener in shopping, a correlation table and a timeout that reintroduces a distributed synchronous call — the REST call moved, not removed |

Recommendation: **A**, with `GET /orders` (fulfillment's read model) as the observation point. B is
listed so the cost is visible, not because it is cheap.

## 5. Elements — every file this touches

### shopping (publisher)

| Element | Change |
|---|---|
| `checkout/OrderIntake.java` (port) + `FulfilmentOrderIntakeClient` | **deleted**; `CheckoutProcessService` stops calling it |
| `checkout/FulfilmentIntakeConfiguration`, `ServiceTokenClient` | deleted with the client (the service token is no longer needed for this hop) |
| `order/OrderMessage` (new) | the designed record + `from(Order, checkoutId)` |
| `CheckoutProcessService.ordered` | one extra statement: `outbox.append("order-intake", …)` |
| `checkout/CheckoutController` response | drops `order.fulfilment.processingId` (option A) |
| `tools/Outbox` | unchanged |
| migration | none (the table already exists) |
| `cli/pgoutbox/config/shopping.yaml` + `ensure_topics` | declare `order-intake` with `cleanup.policy=delete` |
| architecture test | new rule: a slice may not call fulfillment over HTTP (`FulfilmentOrderIntakeClient` gone proves it) |

### fulfillment (consumer)

| Element | Change |
|---|---|
| `processing/KafkaIntegration` | `@KafkaListener(topics = "order-intake")` → `OrderIntakeService.accept` |
| `processing/OrderIntakeService` | unchanged — the listener is another edge onto the same port |
| `processing/OrderIntakeController` | kept in this increment, removed in the next |
| `build.gradle` | `spring-kafka` is already there; a consumer needs `spring.kafka.consumer.*` (group id, `auto-offset-reset: earliest`) |
| `application.yml` | consumer group already present (`fulfillment-default`); add the listener's group |
| `integration-test` config | Kafka container already exists; assert the listener path |
| errors | a poison message: no DLQ → decide `DefaultErrorHandler` (retry N, then log-and-skip) or stop the partition |

### cross-cutting

| Element | Change |
|---|---|
| `docs/specs/publishing/prototypes/prove.yaml` | nothing (drivers already configured) |
| `docs/specs/message-driven/` (new) | this document + the prove documents below |
| `docs/decisions/` | a decision record superseding the REST hop |
| OTel | see §6 |

## 6. OTel — the span must survive the handover

The chain that has to hold:

```
REST request (checkout)
  └ span S1  ── the agent already creates it
      └ outbox row: headers = {"traceparent":"00-<trace=S1>-<span>-01"}          ← new
          └ sidecar: extract → producer span S2 (parent S1) → record headers     ← new
              └ fulfillment listener: extract → consumer span S3 (parent S1/S2)  ← agent does it
                  └ processing created inside S3
```

| Element | Change | Why it does not work today |
|---|---|---|
| Java writes the context | `CheckoutProcessService` reads the current span context (`io.opentelemetry:opentelemetry-api`, no SDK — the agent supplies it) and passes `traceparent` to `Outbox.append` | the row carries no headers at all |
| `Outbox.append` | one more argument → `headers` JSONB | column exists, default `'{}'`, unused |
| sidecar extracts | W3C propagator on the row's `headers.traceparent` | it decodes headers but **does not publish them** (`internal/publisher/kafka.go` sets no `Headers`) |
| sidecar produces the record with headers | `sarama.ProducerMessage.Headers` | same |
| sidecar emits a span | OTel SDK + OTLP gRPC to `otel-collector:4317`, `OTEL_SERVICE_NAME=pgoutbox-<svc>` | the vendored tree has **no telemetry** (removed during adaptation) |
| fulfillment consumes | spring-kafka + agent → span per record, parent from the header | enabled for free once the header exists |

### What can be proven, and what cannot

| Claim | Provable? |
|---|---|
| the outbox row carries a well-formed `traceparent` | yes — unit test with a fake span context; live: the row is deleted, so a `BEFORE DELETE` trigger capture (the pattern `OutboxTest` already uses) |
| the Kafka record carries that same header | yes — `kafka-dump-log.sh` shows record headers |
| the sidecar's span has that parent | yes — the sidecar logs `trace_id` per record |
| the listener continues the same trace | yes in principle (agent + header), needs a live assertion |
| **all of it as a `prove` step** | **no** — `prove` compares bodies only; there is no construct for Kafka record headers. Either the driver grows one (`**capture-header:**` / `filter by header:`) or this stays a service/Gradle test |

## 7. prove scope

| Document | Steps | Assertion |
|---|---|---|
| `order-intake-publication.prove.md` (new) | login → `PATCH /baskets/{id}/checkout` → `PATCH …/delivery` → `PATCH …/recipient` → `POST /checkouts/{id}/confirmation` → `kafka expect: order-intake` | the message on the topic, filtered by `$.orderHash` and equal to the `OrderMessage` golden |
| `order-ingestion.prove.md` (new) | login → `GET /orders` (poll with `**timeout:**`) | the processing exists for that `orderHash` — the observation point that replaces the synchronous reply |
| `basket-archive-publication.prove.md` (existing) | renumbered | the confirmation golden loses `order.fulfilment.processingId` under option A |

There is no prove assertion for "no REST call was made": that is an architecture test
(`ArchitectureTest`), not a document.

## 8. Risks and open decisions

| Ref | Risk / decision |
|---|---|
| R1 | **Checkout's response changes** under A (no `processingId`). Consumers of the checkout API must be told; the prove golden changes. |
| R2 | **At-least-once delivery** — a replay re-invokes the listener; the existing `orderHash` dedupe absorbs it, and that is the reason the key is the hash. |
| R3 | **Poison message**: no DLQ. Choose retry-then-skip or stop-the-partition; silence is not an option. |
| R4 | **fulfillment now holds a broker client** (listener) while publishing stays broker-free. This breaks the "no Kafka dependency in the service" property for consumers — it must be recorded as the accepted asymmetry. |
| R5 | **Ordering**: 1 partition keeps order; more partitions keep per-`orderHash` order only. |
| R6 | **`spring-kafka` in fulfillment is currently unused** — it exists, and the consumer is its first real use; the shopping service must stay without it. |
| R7 | **Trace header assertion has no prove construct** (§6) — decide: extend the driver or accept a Gradle test. |

## 9. Definition of done

1. `order-intake` exists with `cleanup.policy=delete`, declared in code, and prove fails if it is missing.
2. Checkout publishes `OrderMessage` inside its transaction; the sidecar publishes it unchanged.
3. `FulfilmentOrderIntakeClient`, `OrderIntake` and the service-token client are gone; an architecture
   test fails if shopping calls fulfillment over HTTP.
4. A confirmed checkout creates exactly one processing in fulfillment, and a replay creates none.
5. `prove run` green on the three documents above (publication, ingestion, archive).
6. The Kafka record carries `traceparent` whose trace id equals the sidecar's span and the listener's
   span; the assertion exists somewhere runnable (document or Gradle test, per R7).
7. `./gradlew build`, `sqt check` and the architecture tests green in both services.
