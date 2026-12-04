## 1 Purpose and scope

The shopping service carries a customer from browsing a catalogue to an accepted order: the offers they read,
search and open, the ones they put into the basket and how many of each, which of them they have ticked, what
the selection costs including delivery and when it would arrive, which delivery method they choose, who
receives it, and the one guarded confirmation that turns that into an order fulfilment accepts. It is one
Spring Boot process with three slices — `browsing`, `basket` and `checkout` — and all three are built: browsing
owns what a customer reads before anything is bought, the basket owns what the customer intends to buy, and the
checkout owns the process that makes it binding.

<!-- evidence: services/shopping/src/main/java/shop/shopping/browsing/package-info.java:1-17, services/shopping/src/test/java/shop/shopping/ArchitectureTest.java:112-143, services/shopping/src/main/java/shop/shopping/checkout/package-info.java:1-20 -->

The build it describes is the one that exists: thirteen HTTP routes, four domain tables beside the scaffolded
feature-configuration one, and two cross-slice ports — a handover in, an archive out. Every fact in these pages
is read from that code, from its manifests or from the registers in `docs/specs/browsing-delivery/`,
`docs/specs/basket/` and `docs/specs/checkout/`, which record why each decision was taken.

<!-- evidence: services/shopping/src/main/java/shop/shopping/AppConfiguration.java:61-91, services/shopping/src/main/resources/db/db.changelog.yaml:29-44, services/shopping/src/main/java/shop/shopping/order/BasketArchive.java:4-14, services/shopping/src/main/java/shop/shopping/handover/CheckoutHandovers.java:4-13 -->

### 1.1 What the service is for

The shopping service is where a purchase first shows its real price, its delivery day and its delivery cost,
and then becomes a company obligation. Four consequences follow, and all four are visible in the code rather
than in prose:

- **The price is the provider's, never the service's.** The basket consumes a flattened current price and a
  flattened discount amount per offer and multiplies each by its quantity; the checkout re-reads the same
  offers and reports the movement instead of blocking on it. Neither computes a discount rule and neither
  recomputes a price from a percentage (basket D22, D40; checkout D5, D31).
- **The delivery day is computed, never configured as a range.** One calculation answers one shipment from the
  confirmation instant, the warehouse's cut-off, the lane's transit days and the working calendar the provider
  states — the same code the offer page quotes with and the basket renders per shipment (D17, D18, D22).
- **Availability is decisioned, not stored as an opinion.** Every answering basket route re-reads the offers it
  holds and applies the answer through one ingestion path, so a row's availability can move between two
  commands without any event transport (basket D66, D39).
- **Nothing crosses to fulfilment until the checkout's guard, its re-pricing and its payment confirmation all
  pass.** The order is composed from what the customer confirmed, frozen once, and re-sent byte-identically on a
  retry, so fulfilment sees one order per checkout (checkout D27, D38, RULE-12).

<!-- evidence: docs/specs/basket/log.md:110, services/shopping/src/main/java/shop/shopping/delivery/DeliveryEstimate.java:20-49, services/shopping/src/main/java/shop/shopping/basket/ShipmentEstimates.java:23-56, services/shopping/src/main/java/shop/shopping/checkout/CheckoutRepricing.java:17-40, services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:157-177 -->

### 1.2 What is deliberately not here

| Not in this increment | Why, and where it is recorded |
|---|---|
| A real catalogue behind the three read routes | The provider is **simulated**: one container the deployment runs beside the service, serving the documents the contracts pin. A real catalogue is a contract to satisfy, not a system this service owns (D8, D24) |
| A payment provider | Payment is a **confirmation** behind a port with a fake implementation — no method list, no charge, no provider call (checkout D2, D15) |
| A carrier or pickup-point integration | The delivery method list and its policy are configuration; no carrier is called and no point is searched (checkout D3, D26, D47) |
| Any event transport | No Kafka listener, no producer, no topic: the application path of an observation is in scope, its transport is not (basket D39) |
| Several active baskets per customer | One active basket is enforced by a partial unique index; the plural reading of the earlier decision is deferred (basket D42) |
| A real CRM client | One port with a seeded fixture adapter, so the CRM holds no veto over a checkout (checkout D11, D14) |
| A browsing cache, a recommendation engine or a facet taxonomy of our own | The reads compose what the provider states and recompute no count; the facet groups are the provider's (RULE-2, RULE-4) |
| A contract written with another tool | No Pact contract, no simulator service, no CLI: the executable scenarios are the contract of record (basket D45, checkout DoD2–DoD3, browsing DoD8) |

<!-- evidence: docs/specs/browsing-delivery/09-mock-provider.md:1-16, docs/specs/basket/log.md:109, docs/specs/basket/log.md:115, docs/specs/checkout/log.md:6-7, docs/specs/checkout/log.md:26-28, services/shopping/src/main/java/shop/shopping/browsing/ResultSetView.java:26-28 -->

One stand-in is what a reader will otherwise misread, and it is now two stand-ins of different kinds. The
**provider** answers every read of this context except the basket's own: the offer page, both list surfaces and
the delivery-time configuration come from it, and so does the checkout's re-pricing — that read is the shared
`offer.OfferContentRead` port, answered by the browsing slice's adapter. The **basket's** offer read is still a
seeded fixture inside the basket slice, still read-counter-driven, and that is why the Deployment still runs a
single replica: the counters belong to one process (D38, D67, D72).

<!-- evidence: services/shopping/src/main/java/shop/shopping/browsing/ProviderOfferClient.java:44-50, services/shopping/src/main/java/shop/shopping/browsing/ProviderConfigurationClient.java:38-43, services/shopping/src/main/java/shop/shopping/basket/BasketConfiguration.java:74-91, services/shopping/k8s/base/deployment.yaml:8 -->

The two outbound counterparts are not the same kind of stand-in either. **Fulfilment is real**: the order hop
is an HTTP adapter against the deployed service, so the crossing is exercised end to end. **The CRM is a
fixture** behind a port, and every caller keeps going when it does not answer — a reader who sees
`CRM_UNAVAILABLE` in the vocabulary should know that it never reaches a customer (checkout D11, element 13).

<!-- evidence: services/shopping/src/main/java/shop/shopping/checkout/OrderIntake.java:7-13, services/shopping/src/main/java/shop/shopping/checkout/CustomerData.java:14-28 -->

### 1.3 How to read this document

Part I states what the system is and where its boundary is. Part II states how access to it is decided.
Part III describes what is stored and in which order it is written. Part IV collects the decisions the three
specifications register, because they are the only record of why the system is shaped this way. Part V lists
what the repository could not establish — every gap is numbered, and every chapter that raises one names its
number.
