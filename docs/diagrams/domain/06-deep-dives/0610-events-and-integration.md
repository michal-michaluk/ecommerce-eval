# 0610 — One transport inside the process, HTTP across it, and a broker nobody reads

**Zoom L4 — events and integration.** The whole event mechanism of this shop is Spring's
`ApplicationEventMulticaster`: no Kafka topic, no outbox worker, no `@Async`. The publisher is always an adapter that
has just written, the listener always a component in the consuming context, and both commit or roll back together.
Between the shop's **own** services there is exactly one crossing, and it is an HTTP `POST /orders` — a command whose
answer the caller is waiting for, not a fact. Every other outbound call leaves the shop's own services: the catalogue
provider, the warehouse and the carrier.

```mermaid
flowchart LR
  subgraph WRITE["one transaction"]
    AGG["aggregate: appends to its own events list"]
    ADP["persistence adapter: drain, write, publish"]
    AGG -->|"copy then clear the buffer"| ADP
  end

  ADP --> MC["ApplicationEventMulticaster<br/>synchronous, in the caller's transaction"]
  MC -->|"DomainEvent"| L1["DeliveryStateListener: commands the write model"]
  MC -->|"snapshot and events"| L2["three read-model projections"]

  SHOP["shopping confirm"]
  SHOP -->|"HTTP POST /orders<br/>bearer SCOPE_shopping-service"| INT["fulfilment OrderIntakeController"]
  INT --> AGG

  CAT["catalog offer and pricing"]
  CAT -.->|"OfferPublished, ProductRemoved, PricesChanged<br/>specified as Kafka snapshot events"| GAP1["no consumer anywhere"]
  KAF["fulfilment build.gradle: spring-kafka<br/>plus a test KafkaContainer"] -.->|"zero @KafkaListener and zero @KafkaTemplate in src/main"| GAP2["a broker provisioned for nothing"]
```

## The publisher is the adapter, and the order is write-then-publish

| Rule | What the code does | Evidence |
|---|---|---|
| the aggregate only appends | the adapter copies and clears the buffer, writes the rows, and only then publishes | `docs/arch/microservice-java-spring/integration-events.md:84-85` |
| the adapter drains before the write | copy the buffer into a local list, clear it, then write the row | `services/shopping/src/main/java/shop/shopping/basket/DocumentBasketRepository.java:47-57` |
| and publishes **after** the write | publication is the last statement, so a failed write cannot publish a fact | `services/fulfillment/src/main/java/shop/fulfillment/processing/DocumentOrderProcessingRepository.java:71-76` |
| in the caller's transaction | no `@TransactionalEventListener`, no `@Async` | `docs/arch/microservice-java-spring/integration-events.md:36-38` |
| and nothing deferred | no executor either — a read model updated later is a read model that is wrong now | `docs/arch/microservice-java-spring/integration-events.md:218` |
| one publication per event, and one snapshot per changed write | a no-op command produces no traffic | `docs/arch/microservice-java-spring/integration-events.md:25-26` |
| the order of snapshot and events is unspecified | one adapter may publish the snapshot first and another last | `docs/arch/microservice-java-spring/integration-events.md:27-28` |

Fulfilment states the consequence plainly: a listener sees the event while the row is **still uncommitted**, and the
orders-list projection is the one listener that relies on it (`docs/system/07-write-path.md:22-25`).

## The one crossing between the shop's own services: `POST /orders`

| Aspect | Fact |
|---|---|
| transport | synchronous HTTP, no broker — fulfilment's recorded decision `D9` (`docs/specs/fulfillment/spec.md:83`) |
| inbound route | `POST /orders` (`services/fulfillment/src/main/java/shop/fulfillment/processing/OrderIntakeController.java:28`); scope `SCOPE_shopping-service` declared at `services/fulfillment/src/main/java/shop/fulfillment/AppConfiguration.java:66` |
| who calls | the checkout's confirm, blocking the customer's request, bounded by a connect and a read timeout (`docs/shopping/system/03-context.md:30-34`) |
| credential | the adapter mints and caches its own `SCOPE_shopping-service` token; the client never carries it (`docs/shopping/integrator/02-authentication.md:62-68`) |
| idempotency | the client's `orderHash` plus a digest over the content: the same hash with a different digest throws `ORDER_HASH_CONFLICT` (`services/fulfillment/src/main/java/shop/fulfillment/processing/OrderIntakeService.java:19-32`), which the advice maps to `409` (`services/fulfillment/src/main/java/shop/fulfillment/FulfillmentErrorAdvice.java:37`); a duplicate answers `200` with `duplicate: true` (`services/fulfillment/src/main/java/shop/fulfillment/processing/OrderIntakeController.java:31-45`) |

## Specified, not wired

Three separate things are absent, and only one of them is absent by decision.

| Thing | Where it is specified | What is actually wired |
|---|---|---|
| catalog's snapshot events to shopping | three public types, `OfferPublished` / `PricesChanged` / `ProductRemoved`, drawn as Kafka arrows into shopping (`docs/specs/catalog/13-shopping-events.md:52`, `docs/specs/catalog/17-contexts-inside.md:28-29`) | nothing: shopping declares no broker dependency at all (`services/shopping/build.gradle:26-35`), and its only observation path is the in-request pull |
| a broker or an outbox in fulfilment | explicitly out of scope — "cross-context transport is HTTP, no broker, no outbox" (`docs/specs/fulfillment/spec.md:83`) | no topic, no producer, **and** no consumer: `src/main` contains zero `@KafkaListener` and zero `@KafkaTemplate` |
| a rebuild of a read model by replay | `docs/system/07-write-path.md:48-51` notes a projection *can* be rebuilt by replaying its events | nothing schedules a rebuild (`GAP-9`) |

### The discrepancy worth reporting

Fulfilment provisions a broker it never talks to:

- `services/fulfillment/build.gradle:30` declares `org.springframework.kafka:spring-kafka` as an `implementation`
  dependency, and the test suite pulls `testcontainers-kafka` (`services/fulfillment/build.gradle:46`);
- `services/fulfillment/src/test/java/shop/fulfillment/IntegrationConfiguration.java:14` boots a `KafkaContainer` on
  `confluentinc/cp-kafka:5.4.3` for every integration test;
- `services/fulfillment/src/main/resources/application.yml:14-16` configures `spring.kafka.consumer` with a group id
  and `auto-offset-reset: earliest`;
- and `services/fulfillment/src/main/resources/application.yml:67` configures logging for `org.apache.kafka` — a
  logger for a client that logs nothing.

No `@KafkaListener` and no `@KafkaTemplate` exist anywhere in `services/*/src/main`. The configuration file itself
admits the inheritance (`docs/system/09-event-index.md:32-34`). So a container start, a dependency and two config
blocks are paid for a broker that carries, produces and consumes zero messages — while the only real transport,
`POST /orders`, needed no broker at all. Catalog carries the same pair (`services/catalog/build.gradle:30`,
`services/catalog/src/test/java/shop/catalog/IntegrationConfiguration.java:14`), so this is a copied scaffold rather
than a fulfilment decision.

### The event index's own pointers are shifted

`docs/system/09-event-index.md` is the table a reader is meant to follow from an event name to its record. Its
parenthesised pointers no longer resolve: 13 of the 14 rows name a line that holds a different event.

| Row | The index says | The record actually lives at |
|---|---|---|
| `OrderProcessingStarted` | `docs/system/09-event-index.md:11` → `:39` | `services/fulfillment/src/main/java/shop/fulfillment/kernel/DomainEvent.java:31` |
| `EmployeeAssigned` | `:43` (same table) | `services/fulfillment/src/main/java/shop/fulfillment/kernel/DomainEvent.java:34` |
| `StockChanged` | `:68` (same table) | `services/fulfillment/src/main/java/shop/fulfillment/kernel/DomainEvent.java:50` |
| `DeliveryStateNotified` | `docs/system/09-event-index.md:23` → `:98` | `services/fulfillment/src/main/java/shop/fulfillment/kernel/DomainEvent.java:70` |

The prose of that chapter is accurate — it is the pointers that drifted, which is why the pages here cite the
`kernel/DomainEvent.java` records directly rather than the index.
