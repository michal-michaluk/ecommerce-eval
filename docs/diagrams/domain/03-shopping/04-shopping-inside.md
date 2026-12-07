# 04 — Inside shopping: three slices, eight concept packages, one process

**Zoom L3 — shopping.** One process, three slices (`browsing`, `basket`, `checkout`) and eight concept packages
they share. The slice is the unit of ownership and every type it owns is **package-private**, so a second slice
cannot compile against it. The eight concept packages hold only what is safe to share: public records, enums, the
two contract interfaces and one exception — no aggregate, no service, no Spring import.

```mermaid
flowchart TB
  CUST(["Customer"])

  subgraph P["one process — services/shopping"]
    direction TB
    subgraph S1["slice: browsing (read-only)"]
      B1["CatalogController<br/>SearchController<br/>OfferController"]
      B2["BrowsingService<br/>ResultSetComposition"]
      B3["ProviderOfferClient<br/>ProviderResultSetClient<br/>ProviderConfigurationClient"]
    end
    subgraph S2["slice: basket"]
      A1["BasketEditor — merge · quantity<br/>selection · removal · archiving"]
      A2["BasketPriceCalculation<br/>ShipmentEstimates<br/>OfferAvailabilityDecision"]
      A3["OfferCatalog port + fixture<br/>5 controllers · 1 list projection"]
    end
    subgraph S3["slice: checkout"]
      K1["CheckoutProcessEditor<br/>re-price · choose · confirm<br/>mark ordered · release"]
      K2["CheckoutRepricing · DeliveryMethodsPolicy<br/>CheckoutGuard · OrderComposition"]
      K3["4 ports: OfferContentRead<br/>PaymentConfirmations · CustomerData<br/>OrderIntake"]
    end
    CONCEPT["concept packages<br/>money · customer · delivery · offer<br/>payment · order · handover · error"]
  end

  MOCK["simulated provider :8090"]
  FUL["fulfilment POST /orders"]
  PAY["fake payment port"]
  CRM["CRM fixture"]
  DB[("PostgreSQL<br/>basket · basket_summary<br/>checkout_process · last_recipient")]

  CUST --> S1
  CUST --> S2
  CUST --> S3
  B3 --> MOCK
  S2 -->|"command: handover<br/>(may be refused)"| S3
  S3 -->|"command: ordered archives<br/>the basket"| S2
  K3 --> FUL
  K3 --> PAY
  K3 --> CRM
  K2 --> CONCEPT
  A2 --> CONCEPT
  S2 --- DB
  S3 --- DB
```

## The three slices, as responsibilities and not as folders

| Slice | What it decides | What it writes | Type that is the only door |
|---|---|---|---|
| `browsing` | the page size, `pages`, sort fallback, four refusals (`PAGE_OUT_OF_RANGE`, `NO_RESULTS`, `QUERY_REQUIRED`, `OFFER_NOT_FOUND`) | **nothing** — no repository, no aggregate, no table | `BrowsingService` |
| `basket` | one row per offer (a repeated add **merges**), what the selection is worth, availability, one estimate per seller shipment | the basket and its list read model | `BasketEditor` |
| `checkout` | whether the purchase may happen (five guard conditions), what exactly it is (immutable order + `orderHash`), how far the total moved | the checkout process, the frozen order, the last recipient | `CheckoutProcessEditor` |

Evidence: `docs/shopping/system/02-architecture.md:13-30` (browsing), `docs/shopping/system/02-architecture.md:50-70` (basket), `docs/shopping/system/02-architecture.md:72-98` (checkout).

## The one edge that is a command, and why

The two slices talk through **commands, not events** — because the basket has to learn whether checkout *took*
the handover, and an event cannot refuse (`docs/shopping/system/02-architecture.md:139-141`).

```mermaid
sequenceDiagram
  autonumber
  participant C as Customer
  participant BS as basket slice
  participant CO as checkout slice
  participant FU as fulfilment

  C->>BS: PATCH /baskets/{basketId}/checkout
  BS->>BS: BasketEditor composes handover<br/>rows · sellers · quantities · availability<br/>4 totals · checkoutId · revision · digest
  BS->>CO: handover (in-process command)
  CO-->>BS: accepted (checkoutId keyed by basket)
  Note over BS: basket stays ACTIVE and editable
  C->>CO: PATCH delivery · PATCH recipient
  C->>CO: POST /confirmation
  CO->>CO: CheckoutGuard — five conditions<br/>payment amount compared in fine units
  CO->>FU: POST /orders (frozen, orderHash)
  FU-->>CO: 201 first time · 200 replay
  CO->>BS: ordered → archive this basket
```

The archive is the only path to `archived`: `services/shopping/src/main/java/shop/shopping/basket/BasketArchiveService.java:22-30`.

## The concept packages are the domain's vocabulary

| Package | What it holds | Why it is shared |
|---|---|---|
| `money` | `Money` (an integer one digit finer than the currency's minor unit), `Totals` (four amounts) | so no slice rounds on its own — nothing is rounded until an amount leaves the service |
| `offer` | `Availability` (3 statuses + a `stale` flag), the offer document, `OfferContentRead` | the one read that both the basket and the checkout re-price against |
| `delivery` | `DeliveryEstimate`, `EstimateReason` (exactly five), `WorkingCalendar`, `QuotedEta`, `Shipment` | one computed day per seller shipment, never a basket-level date |
| `customer` | address, contact, `Recipient` with its invoicing half, the caller the token states | the recipient belongs to the checkout and is reused next visit |
| `handover` | `Handover` with its content digest, per-shipment estimates, the in-process contract | the seam between two slices |
| `order` | the frozen order with lines, delivery, location, payment, invoicing; the archive contract | what crosses to fulfilment, carrying no money |
| `payment` | the request and the confirmation | the fake port's shape |
| `error` | the one unchecked exception every slice refuses with | a single error envelope |

Evidence: `docs/shopping/system/02-architecture.md:100-120`, `docs/shopping/business/02-glossary.md:35-37` (the finer unit), `docs/shopping/business/02-glossary.md:107-113` (five reasons).

## Direction of dependency, both halves checked

```mermaid
flowchart LR
  SL["a slice<br/>(browsing · basket · checkout)"] --> CP["a concept package<br/>(money · offer · delivery · …)"]
  CP --> CP2["another concept package"]
  SL -. "forbidden" .-> SL2["another slice"]
  CP -. "forbidden" .-> SL
  X["error package"] --> CP
```

Six rules, one per ordered pair of slices: `services/shopping/src/test/java/shop/shopping/ArchitectureTest.java:119-147`; the shared-model allow-list they are built on is `services/shopping/src/test/java/shop/shopping/ArchitectureTest.java:34-40`.

## Number the domain in this service

| Count | What |
|---|---|
| 3 | slices — the only writable units |
| 8 | concept packages |
| 13 | HTTP routes (3 browsing · 6 basket · 4 checkout) |
| 4 | tables — `basket`, `basket_summary`, `checkout_process`, `last_recipient` |
| 2 | contracts between slices, both commands |
| 4 | secondary ports in the checkout (`OfferContentRead`, `PaymentConfirmations`, `CustomerData`, `OrderIntake`) |
| 4 | stand-ins: the simulated provider, the basket's own offer fixture, the fake payment port, the CRM fixture |
