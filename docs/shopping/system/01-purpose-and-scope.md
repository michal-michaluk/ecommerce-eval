## 1 Purpose and scope

The shopping service carries a customer from an assembled basket to an order: the offers they put into the
basket, how many of each, which of them they have ticked, what the selection costs including delivery, which
delivery method they choose, who receives it, and the one guarded confirmation that turns that into an order
fulfilment accepts. It is one Spring Boot process with two slices — `basket` and `checkout` — and both are
built: the basket owns what the customer intends to buy, the checkout owns the process that makes it binding.

<!-- evidence: services/shopping/src/test/java/shop/shopping/ArchitectureTest.java:63-84, services/shopping/src/main/java/shop/shopping/checkout/package-info.java:1-20 -->

The build it describes is the one that exists: ten HTTP routes, four domain tables beside the scaffolded
feature-configuration one, and two cross-slice ports — a handover in, an archive out. Every fact in these
pages is read from that code, from its manifests or from the registers in `docs/specs/basket/` and
`docs/specs/checkout/`, which record why each decision was taken.

<!-- evidence: services/shopping/src/main/java/shop/shopping/AppConfiguration.java:61, services/shopping/src/main/resources/db/db.changelog.yaml:29-44, services/shopping/src/main/java/shop/shopping/order/BasketArchive.java:4-14, services/shopping/src/main/java/shop/shopping/handover/CheckoutHandovers.java:4-13 -->

### 1.1 What the service is for

The shopping service is where a purchase first shows its real price, its delivery time and its delivery
cost, and then becomes a company obligation. Three consequences follow, and all three are visible in the code
rather than in prose:

- **The price is the catalog's, never the service's.** The basket consumes a flattened current price and a
  flattened discount amount per offer and multiplies each by its quantity; the checkout re-reads the same
  offers and reports the movement instead of blocking on it. Neither computes a discount rule and neither
  recomputes a price from a percentage (basket D22, D40; checkout D5, D31).
- **Availability is decisioned, not stored as an opinion.** Every answering route re-reads the offers it
  holds and applies the answer through one ingestion path, so a row's availability can move between two
  commands without any event transport (basket D66, D39).
- **Nothing crosses to fulfilment until the checkout's guard, its re-pricing and its payment confirmation
  all pass.** The order is composed from what the customer confirmed, frozen once, and re-sent byte-identically
  on a retry, so fulfilment sees one order per checkout (checkout D27, D38, RULE-12).

<!-- evidence: docs/specs/basket/log.md:110, services/shopping/src/main/java/shop/shopping/basket/BasketPriceCalculation.java:54-64, services/shopping/src/main/java/shop/shopping/checkout/CheckoutRepricing.java:15-44, services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:157-177 -->

### 1.2 What is deliberately not here

| Not in this increment | Why, and where it is recorded |
|---|---|
| An HTTP client for the offer read | Neither the basket's nor the checkout's provider read exists yet; both ports are answered by seeded fixture adapters (basket D38/D60, checkout D46, D53) |
| A payment provider | Payment is a **confirmation** behind a port with a fake implementation — no method list, no charge, no provider call (checkout D2, D15) |
| A carrier or pickup-point integration | The delivery method list and its policy are configuration; no carrier is called and no point is searched (checkout D3, D26, D47) |
| Any event transport | No Kafka listener, no producer, no topic: the application path of an observation is in scope, its transport is not (basket D39) |
| Several active baskets per customer | One active basket is enforced by a partial unique index; the plural reading of the earlier decision is deferred (basket D42) |
| A real CRM client | One port with a seeded fixture adapter, so the CRM holds no veto over a checkout (checkout D11, D14) |
| A contract written with another tool | No Pact contract, no simulator service, no CLI: the executable scenarios are the contract of record (basket D45, checkout DoD2–DoD3) |

<!-- evidence: docs/specs/basket/log.md:109, docs/specs/basket/log.md:112, docs/specs/basket/log.md:115, docs/specs/checkout/log.md:6-7, docs/specs/checkout/log.md:26-28, docs/specs/checkout/log.md:74, services/shopping/src/main/java/shop/shopping/checkout/FixturePaymentConfirmations.java:10-12 -->

Two stand-ins are what a reader will otherwise misread. The **offer catalogue** is a port whose only
implementation in this increment is a fixture: the basket's is seeded from a ConfigMap key, the checkout's is
seeded by whoever constructs it and ships the basket contract's own two offers. Neither is a catalogue — no
search, no browsing, no reservation — and the basket fixture's read counters belong to one process, which is
why the Deployment runs one replica (basket D67, D72; checkout D53).

<!-- evidence: services/shopping/docs/offer-fixture.md:3-7, services/shopping/k8s/base/configmap.yaml:12-17, services/shopping/src/main/java/shop/shopping/checkout/FixtureOfferSnapshotRead.java:15-20, services/shopping/k8s/base/deployment.yaml:8 -->

The two outbound counterparts are not the same kind of stand-in. **Fulfilment is real**: the order hop is an
HTTP adapter against the deployed service, so the crossing is exercised end to end. **The CRM is a fixture**
behind a port, and every caller keeps going when it does not answer — a reader who sees `CRM_UNAVAILABLE` in
the vocabulary should know that it never reaches a customer (checkout D11, element 13).

<!-- evidence: services/shopping/src/main/java/shop/shopping/checkout/OrderIntake.java:7-13, services/shopping/src/main/java/shop/shopping/checkout/CustomerData.java:14-28 -->

### 1.3 How to read this document

Part I states what the system is and where its boundary is. Part II states how access to it is decided.
Part III describes what is stored and in which order it is written. Part IV collects the decisions the two
specifications register, because they are the only record of why the system is shaped this way. Part V lists
what the repository could not establish — every gap is numbered, and every chapter that raises one names its
number.
