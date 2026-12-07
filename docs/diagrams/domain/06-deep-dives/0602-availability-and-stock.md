# 0602 — Availability: three statuses from one observation, and a `stale` flag that blocks nothing

**Zoom L4 — availability and stock.** `Availability` is a **total** function from exactly one `OfferObservation` to
one of three statuses plus a flag: `available`, `outOfStock`, `unavailable`, and `stale` beside any of them — five
outcomes, not three, because two branches are stale. `outOfStock` and `unavailable` both **block** a handover; `stale`
alone never does, because the blocking test reads the status and nothing else. Nothing here reserves stock: an add can
be refused for an archived basket, a currency mismatch or an unreadable offer, never for stock — no step compares the
added quantity with the stock units — and the first check that can refuse a stocked row is the handover.

```mermaid
flowchart TD
  O["OfferObservation<br/>offerId · offerState · stock · readAt"]
  O --> D{"offerState"}
  D -->|"notRead"| U1["unavailable · notRead · stale"]
  D -->|"removed"| U2["unavailable · removedFromOffer · fresh"]
  D -->|"onSale"| S{"stock"}
  S -->|"NotRead"| A2["available · stillOnSale · stale"]
  S -->|"Quantity units"| Q{"units at least 1"}
  Q -->|"yes"| A1["available · stillOnSale · fresh"]
  Q -->|"no"| B1["outOfStock · noStock · fresh"]
  U1 --> BLOCK["blocksHandover<br/>status is not available"]
  U2 --> BLOCK
  B1 --> BLOCK
  A1 --> CROSS["crosses as a Handover.Line"]
  A2 --> CROSS
```

## The decision is total because neither switch has a `default`

One switch over an `enum` and one over a sealed interface — `OfferState`, then `Stock`, a count or "not read" — and no
`default` anywhere, so the compiler proves every observation has exactly one outcome.

```java
return switch (observation.offerState()) {
    case notRead -> Availability.unreadable();
    case removed -> Availability.removed();
    case onSale -> onSale(observation.stock());
};
```

`services/shopping/src/main/java/shop/shopping/basket/OfferAvailabilityDecision.java:13-29`

| `offerState` | `stock` | `status` | `reason` | `stale` | Factory |
|---|---|---|---|---|---|
| `notRead` | anything | `unavailable` | `notRead` | **true** | `Availability.unreadable()` |
| `removed` | anything | `unavailable` | `removedFromOffer` | false | `Availability.removed()` |
| `onSale` | `NotRead` | `available` | `stillOnSale` | **true** | `Availability.availableWithoutStockRead()` |
| `onSale` | `Quantity` at least 1 | `available` | `stillOnSale` | false | `Availability.available()` |
| `onSale` | `Quantity` of 0 | `outOfStock` | `noStock` | false | `Availability.outOfStock()` |

All five factories, plus the sealed `Stock` they switch on:
`services/shopping/src/main/java/shop/shopping/offer/Availability.java:25-43`,
`services/shopping/src/main/java/shop/shopping/offer/OfferObservation.java:14-26`.

## Two statuses block; the flag is a flag

| Question | The one predicate that answers it | Evidence |
|---|---|---|
| does this row stop a handover? | `status != Status.available` — `stale` is not consulted | `services/shopping/src/main/java/shop/shopping/offer/Availability.java:45-47` |
| what does the refusal say per row? | `HandoverRefusal(offerId, status, stale)` — the flag travels so the screen can be honest, the status decides | `services/shopping/src/main/java/shop/shopping/handover/HandoverRefusal.java:7-17` |
| where is it raised? | over the **selected** rows only: `NOTHING_SELECTED`, else `BLOCKED_BY_ITEMS` | `services/shopping/src/main/java/shop/shopping/basket/BasketEditor.java:237-249` |
| what unblocks it? | **deselection** — `select` never consults availability; the blocked row is simply not counted | `services/shopping/src/main/java/shop/shopping/basket/BasketEditor.java:78-87`, `services/shopping/src/main/java/shop/shopping/basket/BasketItem.java:35-37` |

## Nothing is reserved: an add is a statement of intent

| Step of an add | What the code actually does | Evidence |
|---|---|---|
| resolve the offer | one read of the basket's own `OfferCatalog`; a record that is absent **or** `notRead` is `OFFER_READ_UNAVAILABLE` | `services/shopping/src/main/java/shop/shopping/basket/BasketService.java:193-199`, `services/shopping/src/main/java/shop/shopping/basket/BasketService.java:207-209` |
| decide, then apply | the row is stored with whatever the decision returned — including `unavailable`; merge or append, `revision + 1`, one event | `services/shopping/src/main/java/shop/shopping/basket/BasketService.java:201-205`, `services/shopping/src/main/java/shop/shopping/basket/BasketEditor.java:43-50` |
| stock arithmetic | **none** — no comparison of `quantity` with `units`, no hold, no expiry | `services/shopping/src/main/java/shop/shopping/basket/BasketEditor.java:125-131` |
| no reservation anywhere | an ArchUnit rule fails the build on any `reserve*` operation, and a stock-holding port is asserted to trip it | `services/shopping/src/test/java/shop/shopping/ArchitectureTest.java:150-158` |

## Two reads, one offer, two possible prices

The basket prices with a seeded fixture; browsing and the checkout's re-pricing read the simulated provider. They are
different sources answering the same offer id, so a basket and a checkout can state two prices for one offer.

```mermaid
flowchart LR
  OFF["offer OF-1001"] --> CAT["basket: OfferCatalog → FixtureOfferCatalog<br/>seed says 99890"]
  OFF --> PRV["browsing: ProviderOfferClient<br/>the only OfferContentRead"]
  CAT --> ROW["BasketItem.lastKnown<br/>crosses as Handover.Line"]
  PRV --> CHK["CheckoutRepricing<br/>handoverPrice vs currentPrice"]
  ROW --> CHK
  CHK --> DIFF["same · cheaper · dearer<br/>reported at the re-price<br/>refused at the confirm"]
```

| Reader | What answers it | The one fact that makes them independent |
|---|---|---|
| the basket, on add and on render | `FixtureOfferCatalog` bean, seeded from `basket.offer-fixture` | seeded `OF-1001` at `current-price: 99890` — `services/shopping/k8s/base/configmap.yaml:57-67` |
| browsing's offer page | `ProviderOfferClient`, the sole `OfferContentRead` | `services/shopping/src/main/java/shop/shopping/browsing/ProviderOfferClient.java:23-24` |
| the checkout's re-price | the same `OfferContentRead`, injected | `services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:42` |
| the proof that they are two sources | `price-changed` answers `101,89` where the seed says `99,89` | `services/shopping/src/main/java/shop/shopping/browsing/ProviderOfferClient.java:40`, `services/shopping/src/main/java/shop/shopping/browsing/ProviderOfferClient.java:114-116` |

Two consequences a reader gets wrong: the fixture's stock answers are a **queue** consumed one per read, so two
successive reads of one offer legitimately disagree
(`services/shopping/src/main/java/shop/shopping/basket/FixtureOfferCatalog.java:198-203`); and the handover carries the
price as a snapshot, never an authority — the re-price reports the movement, the confirm is where a moved total becomes
a refusal (`docs/shopping/business/02-glossary.md:202-206`).
