## 2 Architecture

One process, three slices, eight concept packages they share. The slice is the unit of ownership: every type a
slice owns is package-private, so a second slice cannot compile against it, and the architecture test enforces
that rather than trusting review.

![The one process, its three slices and the concept packages they share.](generated/shopping/diagrams/slices.svg){#fig-slices}

<!-- evidence: services/shopping/src/test/java/shop/shopping/ArchitectureTest.java:20-59, services/shopping/src/main/java/shop/shopping/error/ShoppingException.java:8-19 -->

### 2.1 The browsing slice

The third slice is the smallest and is all reads: three routes, one composition per body, and three adapters
that are the only classes in the process that speak the provider's wire.

| Type | Role |
|---|---|
| `CatalogController`, `SearchController` | element 10's listing and element 11's query: each binds a route, a scope and two numeric parameters, and decides nothing else |
| `OfferController` | element 12's page: element 04's object and element 06's sentence in one answer |
| `BrowsingService` | the slice's three use cases, one method each — the one place where a request becomes an answer |
| `ResultSetComposition` | element 05's pure composition: the page size, `pages`, the sort fallback and the four states |
| `ResultSetView`, `OfferView` | the two bodies, each one record per wire shape, refusal included |
| `ProviderOfferClient`, `ProviderResultSetClient`, `ProviderConfigurationClient` | the three adapters, one per provider route |
| `ProviderHttpClient` | the one wire: the base URL, the two timeouts and the four fault profiles |
| `EstimateProbe` | element 12 RULE-4's probe: the clock's instant unless the deployment lets a caller name one |
| `BrowsingConfiguration` | the three blocks this slice binds — the provider, the probe switch and the rate table |

<!-- evidence: services/shopping/src/main/java/shop/shopping/browsing/package-info.java:1-17, services/shopping/src/main/java/shop/shopping/browsing/BrowsingService.java:15-33, services/shopping/src/main/java/shop/shopping/browsing/BrowsingConfiguration.java:19-33, services/shopping/src/main/java/shop/shopping/browsing/ProviderHttpClient.java:25-45 -->

Three properties of this slice decide what a reader may claim about it:

- **It writes nothing.** No read creates a basket, stores an observation or reserves stock, so the slice owns
  no repository, no aggregate and no table. The three routes are the whole of its state, and the provider's
  documents are the whole of the data.
- **Its two shared ports are the seam to the other slices.** `offer.OfferContentRead` is what the checkout
  re-prices against, and `delivery.DeliveryTimeConfigurationRead` is where the estimate's numbers come from;
  both interfaces live in the concept packages and both implementations are package-private here.
- **The provider is one adapter deep.** Everything the provider states is mapped once, strictly, in the
  adapters — a component a document withholds is a named failure, never a silent `null` — so neither the service
  nor a controller ever touches the wire's shape.
- **The handler binds, the service decides.** A controller carries no branch: the four refusals of the three
  reads are raised in `BrowsingService` (`PAGE_OUT_OF_RANGE`, `NO_RESULTS`, `QUERY_REQUIRED`, `OFFER_NOT_FOUND`),
  and the provider's failures are not caught in the slice. One of the four reads translates them anyway — the
  offer read goes through the shared `offer.OfferContentRead` port, whose adapter turns a provider failure into
  `OfferUnreadable` and so into `503 OFFER_READ_UNAVAILABLE` — while the two result-set reads and the
  configuration read keep the slice's own type and leave as the framework's `500`.

<!-- evidence: services/shopping/src/main/java/shop/shopping/browsing/ProviderOfferClient.java:44-50, services/shopping/src/main/java/shop/shopping/browsing/ProviderConfigurationClient.java:38-43, services/shopping/src/main/java/shop/shopping/browsing/ProviderUnreadable.java:8-31 -->

### 2.2 The basket slice

The slice is an editor aggregate plus the policies that price and date it, and it is deliberately flat: no
`domain/`, `application/` or `adapter/` sub-package, and the stereotype is visible in the file name.

| Type | Role |
|---|---|
| `BasketEditor` | the only object allowed to change a basket: merge, quantity, selection, removal, handover identity, archiving |
| `BasketService` | the primary port: one method per operation, each loading the aggregate, letting it decide and storing it back |
| `BasketPriceCalculation` | element 04's pure calculation over the rows the selection counts |
| `ShipmentEstimates` | element 07's grouping: group the rows by seller, ask the calculation once per shipment, keep one answer per shipment and never an aggregate |
| `OfferAvailabilityDecision` | element 06's total function from one observation to what the basket may say about it |
| `OfferCatalog` and its fixture | element 08's secondary port — package-private, because nothing outside the slice may call it |
| `BasketArchiveService` | the basket's half of the one cross-slice command: `ordered` closes the basket |
| the five controllers and the projection | the wire: six routes, one read model for the list |

<!-- evidence: services/shopping/src/main/java/shop/shopping/basket/BasketEditor.java:22-35, services/shopping/src/main/java/shop/shopping/basket/BasketService.java:27-53, services/shopping/src/main/java/shop/shopping/basket/BasketArchiveService.java:10-23, services/shopping/src/main/java/shop/shopping/basket/OfferCatalog.java:9-17, services/shopping/src/main/java/shop/shopping/basket/ShipmentEstimates.java:23-56 -->

Two properties of this shape matter more than the file list:

- **The aggregate holds no rule of the process.** It reads no clock, publishes nothing and asks nobody
  anything; the instant a handover is composed at is passed in, and the repository drains the event buffer
  after the write. That is what lets the same aggregate be driven by a test, a route and an ingestion
  command without a second wiring (D39).
- **The policies are pure and take configuration, not lookups.** The price calculation receives its rates in
  the constructor and the shipment grouping hands the calculation one shipment at a time, so neither reaches a
  repository or a clock; only the two ports — the offer read and the configuration read — are called (D58,
  element 07 §Role).

<!-- evidence: services/shopping/src/main/java/shop/shopping/basket/BasketEditor.java:32-35, services/shopping/src/main/java/shop/shopping/basket/DocumentBasketRepository.java:34-36, services/shopping/src/main/java/shop/shopping/basket/BasketPriceCalculation.java:30-34, services/shopping/src/main/java/shop/shopping/delivery/DeliveryEstimate.java:14-18 -->

### 2.3 The checkout slice

The checkout is the largest half of the process: an editor aggregate that owns a closed lifecycle, four pure
decisions over the state it holds, and four secondary ports behind package-private interfaces.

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
| `OfferContentRead`, `PaymentConfirmations`, `CustomerData`, `OrderIntake` | the four secondary ports; the first is the shared read the browsing slice answers, a fixture answers two and an HTTP adapter answers fulfilment |
| `CheckoutService` | the in-process handover receiver — the basket's only way in |
| `CheckoutController` | the wire: four routes, all demanding the customer's scope |

<!-- evidence: services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessEditor.java:14-38, services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:37-80, services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcess.java:11-36, services/shopping/src/main/java/shop/shopping/checkout/CheckoutGuard.java:10-38, services/shopping/src/main/java/shop/shopping/checkout/CheckoutController.java:23-51 -->

Three properties of this slice are load-bearing:

- **The lifecycle is closed, with one back-edge.** `open → confirmed → ordered`, no fourth state, and
  `confirmed → open` performed only by a definite fulfilment refusal. `ordered` is irreversible and a retry
  re-decides nothing: a frozen order is re-sent byte-identically (D25, D38, RULE-10, RULE-12).
- **The guard's verdict is never stored.** It is recomputed on every read while `open`, and once an order
  exists the read answers `ready: true` because an order exists (D27).
- **The decisions are pure and carry no framework type.** Re-pricing, the policy, the guard and the
  composition take their inputs as arguments; the wiring converts configuration into model values and the
  adapters are the only classes that know a protocol.

<!-- evidence: services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessEditor.java:18-27, services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:43-48, services/shopping/src/main/java/shop/shopping/checkout/CheckoutConfiguration.java:14-24 -->

### 2.4 The concept packages

There is no single shared package: the types all three slices may read sit in eight concept packages at the
root, one per business concept — `money/` (the amount with its single rounding step, and the four-amount
totals), `customer/` (the one address, the contact, the recipient with its invoicing half, the caller the token
states), `delivery/` (the calculated estimate with its answer, its reasons, its working calendar and its
configuration read; the catalogue entry; the one delivery of a checkout; the rate), `offer/` (the availability
outcome, the offer document with its sections, the shared offer read and its failure), `payment/` (the request
and the confirmation), `order/` (the frozen order with its lines, delivery, location, payment and invoicing, and
the archive contract), `handover/` (the handover with its content digest, its per-shipment estimates and the
in-process contract it arrives through) and `error/` (the one unchecked exception every slice refuses with).

A concept package holds what can be shared safely and nothing else: public records and enums, the contract
interfaces, and the one exception. No aggregate, no service, no controller, no Spring annotation and no framework
import at all — a slice's own types stay package-private, so nothing is shared by being moved.

<!-- evidence: services/shopping/src/main/java/shop/shopping/money/Money.java:9-38, services/shopping/src/main/java/shop/shopping/delivery/Shipment.java:9-41, services/shopping/src/main/java/shop/shopping/delivery/DeliveryEstimate.java:10-53, services/shopping/src/main/java/shop/shopping/offer/OfferContentRead.java:5-37, services/shopping/src/main/java/shop/shopping/handover/Handover.java:17-53 -->

The direction is one-way, and both halves of it are checked: a slice may depend on the concept packages and on
`error/`, a concept package may depend on another concept package, no concept package may depend on a slice, and
the three slices stay closed against each other in both directions — six rules, one per ordered pair.

<!-- evidence: services/shopping/src/test/java/shop/shopping/ArchitectureTest.java:55-62, services/shopping/src/test/java/shop/shopping/ArchitectureTest.java:150-192, services/shopping/src/main/java/shop/shopping/customer/Recipient.java:9-23, services/shopping/src/main/java/shop/shopping/order/OrderInvoicing.java:6-20 -->

The two contracts are the only edges between the slices, and they are commands rather than events for one
reason: the basket has to learn whether checkout took the handover, and an event cannot refuse. Each contract is
an interface in the concept package that owns the concept — `handover.CheckoutHandovers` and
`order.BasketArchive` — and its implementation stays package-private in the slice that implements it.

<!-- evidence: services/shopping/src/main/java/shop/shopping/handover/CheckoutHandovers.java:3-20, services/shopping/src/main/java/shop/shopping/order/ArchivedBasket.java:6-19 -->

### 2.5 What the architecture test enforces

The enforced properties are the ones a reader would otherwise have to take on trust: no slice type is
referenced from another (`basketDependsOnNoCheckoutType`, `checkoutDependsOnNoBasketType`,
`browsingDependsOnNoBasketType`, `browsingDependsOnNoCheckoutType`, `basketDependsOnNoBrowsingType`,
`checkoutDependsOnNoBrowsingType`), no concept package reaches into a slice (`sharedModelDependsOnNoSlice`),
every slice type stays package-private (`structure.slice-package-private`), and no operation whose name begins
with `reserve` is declared anywhere in `shop.shopping` — the last one is how "no route here reserves stock"
becomes a gate instead of a claim, and a deliberately stock-holding port is asserted to fail the rule so the
rule cannot pass by being vacuous.

The browsing slice's six rules are the youngest and tolerate no empty selection: once the slice held its three
adapters, its one service and its configuration, every rule selects a subject of its own, so the scaffolding's
`allowEmptyShould` came off rather than staying as a hole a reviewer cannot see through. Two of the six have
already been observed to fail: an adapter-named class holding a client field in a model-named file turned
`browsingModelDependencies` red, and a browsing type naming a public basket class turned
`browsingDependsOnNoBasketType` red.

<!-- evidence: services/shopping/src/test/java/shop/shopping/ArchitectureTest.java:112-143, services/shopping/src/test/java/shop/shopping/ArchitectureTest.java:198-200, services/shopping/src/main/java/shop/shopping/browsing/BrowsingService.java:15-33, docs/specs/basket/prove-of-done.md:60-61 -->
