## 2 Architecture

One process, two slices, one shared kernel. The slice is the unit of ownership: every type a slice owns is
package-private, so a second slice cannot compile against it, and the architecture test enforces that
rather than trusting review.

![The one process, its two slices and the shared kernel.](generated/shopping/diagrams/slices.svg){#fig-slices}

<!-- evidence: services/shopping/src/test/java/shop/shopping/ArchitectureTest.java:17-30, services/shopping/src/main/java/shop/shopping/kernel/ShoppingException.java:12-18 -->

### 2.1 The basket slice

The slice is an editor aggregate plus the policies that price and date it, and it is deliberately flat: no
`domain/`, `application/` or `adapter/` sub-package, and the stereotype is visible in the file name.

| Type | Role |
|---|---|
| `BasketEditor` | the only object allowed to change a basket: merge, quantity, selection, removal, handover identity, archiving |
| `BasketService` | the primary port: one method per operation, each loading the aggregate, letting it decide and storing it back |
| `BasketPriceCalculation` | element 04's pure calculation over the rows the selection counts |
| `ShipmentEstimates` | element 05's aggregation: group the rows by seller, ask the policy per shipment, keep the latest `to` |
| `OfferAvailabilityDecision` | element 06's total function from one observation to what the basket may say about it |
| `OfferCatalog` and its fixture | element 08's secondary port — package-private, because nothing outside the slice may call it |
| `BasketArchiveService` | the basket's half of the one cross-slice command: `ordered` closes the basket |
| the five controllers and the projection | the wire: six routes, one read model for the list |

<!-- evidence: services/shopping/src/main/java/shop/shopping/basket/BasketEditor.java:18-30, services/shopping/src/main/java/shop/shopping/basket/BasketService.java:17-40, services/shopping/src/main/java/shop/shopping/basket/BasketArchiveService.java:10-25, services/shopping/src/main/java/shop/shopping/basket/OfferCatalog.java:8-15 -->

Two properties of this shape matter more than the file list:

- **The aggregate holds no rule of the process.** It reads no clock, publishes nothing and asks nobody
  anything; the instant a handover is composed at is passed in, and the repository drains the event buffer
  after the write. That is what lets the same aggregate be driven by a test, a route and an ingestion
  command without a second wiring (D39).
- **The policies are pure and take configuration, not lookups.** The price calculation and the estimate
  receive their rates and their days in the constructor, so neither reaches a repository, a clock or a
  configuration utility (D58).

<!-- evidence: services/shopping/src/main/java/shop/shopping/basket/BasketEditor.java:28-29, services/shopping/src/main/java/shop/shopping/basket/DocumentBasketRepository.java:33-35, services/shopping/src/main/java/shop/shopping/basket/BasketPriceCalculation.java:27-31 -->

### 2.2 The checkout slice

The checkout is the second slice and the larger half of the process: an editor aggregate that owns a closed
lifecycle, four pure decisions over the state it holds, and four secondary ports behind package-private
interfaces.

| Type | Role |
|---|---|
| `CheckoutProcessEditor` | the only object allowed to change a checkout: re-price, choose, save, confirm, mark ordered, release |
| `CheckoutProcessService` | the four use cases behind the four routes, each in one transaction |
| `CheckoutProcess` | the immutable snapshot the row stores and every read answers from |
| `CheckoutRepricing` | element 08: the handover re-priced against the offer read, plus three signed differences |
| `DeliveryMethodsPolicy` and its fixture | element 09: for every offered method, can it carry this content to this destination |
| `CheckoutGuard` | element 10: one total function from the state to `allowed` or an ordered list of refusals |
| `OrderComposition` | element 06: the immutable order and its `orderHash`, which fulfilment accepts or replays |
| `ConfiguredDeliveryMethods` | element 04: the configured catalogue, its two amounts and its two kinds |
| `OfferSnapshotRead`, `PaymentConfirmations`, `CustomerData`, `OrderIntake` | the four secondary ports; a fixture answers three of them and an HTTP adapter answers fulfilment |
| `CheckoutService` | the in-process handover receiver — the basket's only way in |
| `CheckoutController` | the wire: four routes, all demanding the customer's scope |

<!-- evidence: services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessEditor.java:12-35, services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:18-22, services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcess.java:9-33, services/shopping/src/main/java/shop/shopping/checkout/CheckoutGuard.java:7-34, services/shopping/src/main/java/shop/shopping/checkout/CheckoutController.java:23-50 -->

Three properties of this slice are load-bearing:

- **The lifecycle is closed, with one back-edge.** `open → confirmed → ordered`, no fourth state, and
  `confirmed → open` performed only by a definite fulfilment refusal. `ordered` is irreversible and a retry
  re-decides nothing: a frozen order is re-sent byte-identically (D25, D38, RULE-10, RULE-12).
- **The guard's verdict is never stored.** It is recomputed on every read while `open`, and once an order
  exists the read answers `ready: true` because an order exists (D27).
- **The decisions are pure and carry no framework type.** Re-pricing, the policy, the guard and the
  composition take their inputs as arguments; the wiring converts configuration into model values and the
  adapters are the only classes that know a protocol.

<!-- evidence: services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessEditor.java:16-25, services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:26-31, services/shopping/src/main/java/shop/shopping/checkout/CheckoutConfiguration.java:12-21 -->

### 2.3 The shared kernel

`kernel/` holds the types both slices may read: the money type with its single rounding step, the
availability outcome with its blocking set, the estimate, the handover record and its content digest, the two
cross-slice contracts and the one unchecked exception the service raises. It holds no slice type, and no
slice type escapes it.

<!-- evidence: services/shopping/src/main/java/shop/shopping/kernel/Money.java:7-30, services/shopping/src/main/java/shop/shopping/kernel/Availability.java:23-45, services/shopping/src/main/java/shop/shopping/kernel/Handover.java:43-60, services/shopping/src/main/java/shop/shopping/kernel/BasketArchive.java:4-14 -->

The two contracts are the only edges between the slices, and they are commands rather than events for one
reason: the basket has to learn whether checkout took the handover, and an event cannot refuse.

<!-- evidence: services/shopping/src/main/java/shop/shopping/kernel/CheckoutHandovers.java:4-13, services/shopping/src/main/java/shop/shopping/kernel/ArchivedBasket.java:6-13 -->

### 2.4 What the architecture test enforces

The enforced properties are the ones a reader would otherwise have to take on trust: no basket type is
referenced from checkout and no checkout type from basket, every slice type stays package-private, and no
operation whose name begins with `reserve` is declared anywhere in `shop.shopping` — the last one is how
"the basket never reserves stock" becomes a gate instead of a claim, and a deliberately fulfilment-shaped
port is asserted to fail the rule so the rule cannot pass by being vacuous.

<!-- evidence: services/shopping/src/test/java/shop/shopping/ArchitectureTest.java:111-128, docs/specs/basket/prove-of-done.md:60-61 -->
