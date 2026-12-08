# 03 — The context map: two mechanisms inside, two transports between

**Zoom L2 — context map.** Inside a service a context may talk to a sibling through **exactly two** mechanisms: a
published record (in-process event) or a contract port implemented by a mediator. Between services there are also
**exactly two**: synchronous HTTP, and — specified but not wired — Kafka snapshot events. Nothing else is
available, and that is not a convention: one `ArchitectureTest` per service holds the allow-lists, so an edge
cannot appear without editing them (per-context `ArchitectureOf{Context}Test` classes exist only on
`feat/catalog-service`).

```mermaid
flowchart LR
  subgraph S["shop.shopping"]
    direction LR
    BR["browsing"]
    BA["basket"]
    CO["checkout"]
    K1["money · offer · delivery<br/>customer · handover · order · payment"]
    BR -- "P: OfferContentRead" --> K1
    K1 -- "P: DeliveryTimeConfigurationRead" --> BR
    BA -- "P: order port<br/>(archive at ordered)" --> CO
    CO -- "P: BasketArchive (command)" --> BA
  end

  subgraph F["shop.fulfillment"]
    direction LR
    PR["processing"]
    PA["parcel"]
    OR["orders · customer · issues (read models)"]
    KE["kernel"]
    PR -- "E: snapshot per changed write" --> OR
    PR -- "P: carrier + warehouse ports" --> PA
    PR --- KE
    PA --- KE
    OR --- KE
  end

  subgraph K["shop.catalog — 119 files on feat/catalog-service"]
    direction LR
    OF["offer"]
    PC["pricing"]
    RV["review"]
    QU["quality"]
    RD["reads"]
    OF -- "E: OfferDraftChanged<br/>OfferVersionFrozen<br/>OfferRemoved" --> RD
    RV -- "E: ReviewRequested · Accepted<br/>Rejected · Withdrawn" --> RD
    PC -- "E: PricingChanged" --> RD
    RV -- "P: QualityFindings" --> QU
    RV -- "P: OfferPublication" --> OF
  end

  CO ==>|"H: POST /orders<br/>OAuth2 client credentials"| PR
  BR ==>|"H: three read routes"| MOCK["simulated provider<br/>mock.js :8090"]
  OF -. "K: OfferPublished · ProductRemoved" .-> BA
  PC -. "K: PricesChanged" .-> BA
```

## The four patterns, and where each one is used

| Pattern | Mechanism | Where it is used here | Enforced by |
|---|---|---|---|
| event (in-process published record) | Spring `ApplicationEventMulticaster` — no Kafka, no outbox, no `@Async` | `processing` → the three read models; catalog's five contexts → `reads` | `docs/arch/microservice-java-spring/integration-events.md:18` |
| contract port + mediator | interface declared by the **consumer**, implemented in the consumer or in `mediators/` — the only package that may name two contexts | `basket`'s order port; `review`'s `QualityFindings`, `OfferPublication`, `OfferDraftSnapshot` | `docs/arch/microservice-java-spring/context-boundaries.md:5-33` |
| synchronous HTTP | `POST /orders` inbound to fulfilment; three read routes outbound to the provider | the only inter-service transport in the running system | `docs/specs/fulfillment/spec.md:83` (`D9`) |
| snapshot events over a broker | Kafka topic `catalog.offer.events.v1` | catalog spec + `feat/catalog-service` only — **not wired on this tree**: shopping has no broker dependency | `docs/specs/catalog/17-contexts-inside.md:28-29` |

## Why "two mechanisms" is the domain's real constraint

The boundary is a **compile-time** fact, not a diagram: every type a slice owns is package-private, so a second
slice cannot compile against it (`docs/shopping/system/02-architecture.md:3-8`), and `tools/` is one-way — a
context may use it, `tools` never names a context (`docs/arch/microservice-java-spring/context-boundaries.md:19`).

Consequence worth stating: a context cannot call a sibling's `*Service`, `*Repository` or model type even if the
compiler would allow it, because `servicesIsolation` and `modelIsolation` red the build. The diagram above is
therefore a picture of what **can** exist, not of what happens to exist.

## Shared kernel is per service, not per system

| Service | What sits in its shared kernel | Exposed to whom |
|---|---|---|
| `shopping` | `money` (`Money`, `Totals`), `offer` (`Availability`, `OfferContentRead`), `delivery`, `customer`, `handover`, `order`, `payment`, `error` | the three slices, through declared ports only |
| `fulfillment` | `kernel` (`Order`, `ProcessingState`, `Payment`, `Address`) | all five slices — `processing`, `parcel`, `orders`, `customer`, `issues` |
| `catalog` | `ProductDescription` (+ its `Draft`) — listed in `sharedKernelExposed` on `feat/catalog-service`; this tree's allow-lists are empty, carries no identity or lifecycle | `pricing`, `review`, `quality`, `reads` |

There is **no shared kernel across services**: the order crosses as a value object in fulfilment's `kernel`
(`services/fulfillment/src/main/java/shop/fulfillment/kernel/Order.java:55-58`), built from shopping's own
`order` package (`services/shopping/src/main/java/shop/shopping/order/Order.java:20`), and the two are joined only
by the JSON contract of `POST /orders`.

## What disagrees with the map

| Finding | Detail | Evidence |
|---|---|---|
| **a broker is provisioned for a service that has none** | `fulfillment` declares `implementation "org.springframework.kafka:spring-kafka"`, a `kafka.consumer.group-id`, and an integration test that boots a `KafkaContainer` — while `src/main` contains **zero** `@KafkaListener`/`@KafkaTemplate` and `D9` records "no broker, no outbox" | `services/fulfillment/build.gradle:30`, `services/fulfillment/src/main/resources/application.yml:14-16`, `services/fulfillment/src/test/java/shop/fulfillment/IntegrationConfiguration.java:14-18`, `docs/specs/fulfillment/spec.md:83` |
| the workspace-level context diagram is out of date | `docs/diagrams/context-services.mmd:1` says "the two services" and treats `shopping` as an outside party; `services/shopping` is a full 181-file service in this repository | `docs/diagrams/context-services.mmd:1-16` |
| conformance is one-way | shopping **conforms** to the catalogue's offer shape through the simulated provider, so the provider's documents are the contract of record — not shopping's reading of them | `docs/shopping/business/02-glossary.md:145-148`, `services/shopping/src/main/resources/application.yml:91-101` |
