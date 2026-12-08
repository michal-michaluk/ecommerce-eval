# browsing-delivery — product detail page and real delivery estimate

Session anchor: [#167](https://github.com/michal-michaluk/ecommerce-eval/issues/167) — `browsing and delivery estimate — specification session`, sub-issue of #2, claimed 2026-12-03 (D5). Process: `specification` steps 0–7. Folder landed step by step.

## Purpose

Show offers to a customer and tell them when the goods will arrive: the category listing and the query
results (surface **S2**), one offer (surface **S3**), and the delivery estimate all three carry. The
basket, checkout and fulfilment keep their own slices.

The delivery estimate replaces the fixed `now + 2 … now + 4` day range that
`docs/specs/basket/05-basket-delivery-estimate.md` shipped as a decision (D36, D58) because the
algorithm was never specified (D16, issue #71).

## Scope (accepted — Q1, Q3)

- **In scope:** three UI surfaces — S2 listing and query results (`catalog`), and S3 Product detail (PDP);
  the objects they render (offer content, result set, quoted ETA); the delivery estimate calculation
  itself. This supersedes the PDP-only scope of D2 (see D11).

**It ships as a vertical slice of `services/shopping`, not as a new microservice** (D6): one package
`shop.shopping.browsing` next to `shop.shopping.basket` and `shop.shopping.checkout`, in the service
whose `AGENTS.md:4` states "Vertical slices — bounded contexts as sub-packages".
- **Out of scope:** S2 listing, filters, facets, sort, pagination, query results (Q3 = PDP only);
  S1 discovery/crawl; basket, checkout, order, fulfilment, returns handling.
- **Deferred / detached:**
  - category and query-result captures — no longer detached, D11 brought them back;
  - **`set block`** (`Zamów zestaw w jednej przesyłce`, four items, 166,47 zł, 04 in the charger capture): no knowledge-base term, no model, and it does not feed the estimate or the result set — **Deferred** (Q15), to return as its own spec;
  - **L2, the promised delivery date after confirmation**: not this spec (D14).

## Vocabulary (accepted — Q4)

The knowledge base is the naming authority. Adopted terms, with the term this folder drops:

| Adopted (KB) | KB definition | Replaces | Seen in the capture as |
| --- | --- | --- | --- |
| **PDP** / product detail page / surface **S3** | "the one surface where four publishers all have something to say" — `catalog/presentation/product-detail-presentation.md:3`, `catalog/presentation/README.md:35` | "PDP" | the whole page |
| **offer** | "one offer, its price, options, availability" — `catalog/presentation/README.md:35` | — | `Numer oferty: 17215270927` |
| **variant**, **variant attributes** | `color`, `size`, `material`, `pattern` — `product-detail-presentation.md:28` | "wariant" as a loose word | `Kolor/Wzór`, `Liczba portów`, `Liczba urządzeń ładowanych jednocześnie`, `Przewód w zestawie`, `Prąd wyjściowy` |
| **availability** (`ItemAvailability`) | closed enumeration — `product-detail-presentation.md:97-99` | — | `z 781 sztuk` |
| **condition** (`itemCondition`) | `NewCondition`/`RefurbishedCondition`/`UsedCondition` — `product-detail-presentation.md:99-100` | — | `Stan: Nowy` |
| **other sellers** / `AggregateOffer` | `lowPrice`, `highPrice`, `offerCount` — `product-detail-presentation.md:74-77` | — | `Ten produkt od innych sprzedających (71)` |
| **parameters** / `additionalProperty` | — `product-detail-presentation.md:33` | — | `Parametry` table |
| **ratings and reviews** / `aggregateRating`, `review` | — `product-detail-presentation.md:32` | — | `4,87 (79 ocen | 21 recenzji)` |
| **delivery estimate** | named PDP element — `product-detail-presentation.md:159` | **"delivery promise"** | `Przed mikołajkami (jutro) – kup do 18:00`, `za 0 zł ze SMART` |
| **quoted ETA (L1)**, **promised delivery date (L2)**, **carrier leg (L3)** | three levels, never merged — `delivery/transit-time/promise-vs-reality.md:7-15` | — | the L1 sentence on the PDP |
| **cut-off**, **dispatch day**, **transit days**, **working day**, **calendar days** | `delivery/transit-time/estimation-model.md:20-46` | — | `kup do 18:00` |
| **`offers.shippingDetails`**, **`hasMerchantReturnPolicy`** | `product-detail-presentation.md:30-31` | — | delivery and returns blocks |
| **breadcrumb** | `listing-and-facets.md:118-121` | — | `Allegro / Elektronika / …` |

Dropped as non-terms: **"PDP"** → PDP. **"delivery promise"** → delivery estimate (the KB's
word for the buyer-facing sentence is *quoted ETA*, L1). **"bundle"** has no KB term at all — the
charger capture carries a `Zamów zestaw w jednej przesyłce` block; it is named or detached in Q15.

## Input materials (Step 1, accepted)

| # | Source | Type | What it is | Use for | Status |
| --- | --- | --- | --- | --- | --- |
| 1 | `docs/raw/ecommerce-eventstorming.jpg` | diagram | event-storming board, 5 lanes, 7961×2009 | actors, commands, events, policies, boundaries | fact |
| 2 | `docs/raw/ecommerce-eventstorming.improved.srt` | transcript | 153 timed cues, 32 min | verbatim narration | fact |
| 3 | `docs/raw/ecommerce-eventstorming.txt`, `.md` | transcript | raw dump + cleaned chaptered summary | cross-check of #2 | fact |
| 4 | `docs/raw/offer-lego.png` | screenshot | earlier PDP reference, 3062×26298 | PDP shape across two marketplaces | **missing** on this branch — `git show dea3455:docs/raw/offer-lego.png` |
| 5 | `docs/raw/materials/README.md` | doc | provenance table, known gaps | which source backs which derived file | fact |
| 6 | `docs/raw/UGREEN CM511 15596 Hub … Allegro.png` | screenshot | PDP 3840×13216, offer 17215270927: 85,67 zł SMART, 2 variant dimensions, 71 other sellers, L1 `Przed mikołajkami (jutro) – kup do 18:00` | PDP elements, variant model, estimate sentence | fact |
| 7 | `docs/raw/UGREEN Nexode Air … szara … Allegro.png` | screenshot | PDP 3840×14068, offer 15817326864: 97,93 zł SMART, 4 variant dimensions, 102 other sellers, set block 166,47 zł | second PDP sample, variants driven by a numeric parameter | fact |
| 8 | `docs/raw/Elektronika - Allegro … .png` | screenshot | category landing 3840×8474 | S2 listing — in scope again by D11 | fact |
| 9 | `docs/raw/Iphone Charger w Elektronika … .png` | screenshot | query results 3840×41546, 2 000 ofert, 13 facet groups | S2 query results — in scope again by D11 | fact |
| 10 | `docs/specs/basket/05-basket-delivery-estimate.md` | spec | `BasketDeliveryEstimate` interface, I1–I7, config keys, algorithm deferred | the contract this spec replaces or keeps | fact |
| 11 | `docs/specs/basket/log.md` — D16, D36, D58, R1, R7 | register | algorithm deferred; 2–4 day range fixed by decision; gap unrecoverable; out-of-stock lengthens with no value | inherited constraints | fact |
| 12 | `docs/specs/catalog/spec.md`, `docs/specs/catalog/11-offer-visibility.md` | spec | `Visible(offerState, availabilityStart, today)` | what the PDP may assume about visibility | fact |
| 13 | `docs/specs/{basket,checkout,fulfillment}/*` | spec | sibling slices and their decisions | reuse, no contradiction | fact |
| 14 | `docs/api/warehouse-api.md`, `docs/api/inventree-openapi.json` | API contract | stock, reservation, goods issue | availability input to the estimate | fact |
| 15 | `~/.agents/knowledge/ecommerce/catalog/presentation/{README,listing-and-facets,discovery-and-search,product-detail-presentation}.md` | knowledge base | surface map S1–S6, PDP element table, PDP must-have set, 12 things no publisher decides | rules, vocabulary | fact |
| 16 | `~/.agents/knowledge/ecommerce/delivery/transit-time/{estimation-model,inputs-and-data-sources,promise-vs-reality,open-decisions}.md` | knowledge base | promise formula, L1/L2/L3, D1–D10 open, PL legal gaps | the algorithm #71 left deferred | fact |
| 17 | `~/.agents/knowledge/ecommerce/domain-language/` | knowledge base | ubiquitous language, undecided register | naming discipline | fact |
| 18 | [#71](https://github.com/michal-michaluk/ecommerce-eval/issues/71) | ticket | `BasketDeliveryEstimate — implementation`, OPEN, parent #70 | estimate scope anchor | fact |
| 19 | [#2](https://github.com/michal-michaluk/ecommerce-eval/issues/2) | ticket | shopping epic — "Browsing offer — search, product details, current prices, stock" | browsing scope anchor | fact |
| 20 | [#80](https://github.com/michal-michaluk/ecommerce-eval/issues/80), [#121](https://github.com/michal-michaluk/ecommerce-eval/issues/121) | ticket | read-API shape deferred to browsing; delivery-time promise deferred from checkout | donors, boundaries | fact |

### Missing — named, not silently absent

| # | What | Why it matters |
| --- | --- | --- |
| M1 | 71.2 s of transcript `00:14:50–00:16:01` (`materials/transcript.json` `gaps[0]`) | the original estimate reasoning; inherited R1 |
| M2 | `offer-lego.png`, `consignment-note.png`, `goods-issue-note.png` | sources of derived transcriptions, absent on this branch |
| M3 | transit-time table per PL lane and per delivery-point type | KB: "no published table" — `estimation-model.md:116` |
| M4 | own order and dispatch history | greenfield system has none; KB calls it "the only trustworthy empirical base" |
| M5 | carrier contract collection windows | KB: "never public" — `inputs-and-data-sources.md:23` |

## Decisions (accepted)

| ID | Decision | Settles |
| --- | --- | --- |
| D1 | One specification, one folder: `docs/specs/browsing-delivery/` | Q1 |
| D2 | Browsing means **surface S3 Product detail only**; S2 listing/facets/search is out of scope and its captures are detached | Q3 |
| D3 | The knowledge base is the naming authority: **PDP**, **offer**, **variant**, **delivery estimate**, **quoted ETA (L1)**. `PDP` → PDP, `delivery promise` → delivery estimate | Q4 |
| D4 | `docs/adr/01-strategic-software-architecture.md` stays **parked** — not initialised by this spec | Q17 |
| D5 | Session ticket [#167](https://github.com/michal-michaluk/ecommerce-eval/issues/167) `browsing and delivery estimate — specification session`, sub-issue of #2 (verified via GraphQL `parent` and `#2/sub_issues`), claimed, `worklog: session start` posted; **#71 stays open** until this spec lands, then becomes the implementation ticket | Q5 |
| D6 | Browsing is a **vertical slice of `services/shopping`** — package `shop.shopping.browsing`, next to `shop.shopping.basket` and `shop.shopping.checkout`. **No new microservice**, no new deployable, no new database. The delivery estimate extends the existing `basket` slice and its `shop.shopping.delivery` value objects | the "separate microservice?" reading of the earlier slices |
| D7 | The software system is named **`Shopping`**, matching `services/shopping` and epic #2; the name `Shop` used in the first C4 draft is dropped | C4 naming |
| D8 | The PDP's upstream is a **simulated provider API owned by this spec** — a mock adapter plus seeded mock leg data — not a real catalog endpoint and not an event feed. The real integration stays deferred (basket D13/R18 pattern); the simulation is what makes the estimate computable now | Q18 |
| D9 | Availability is three states only: `available`, `outOfStock`, `unavailable`. No stock count, no `z N sztuk`, no stock-capped quantity on the PDP | Q19 |
| D10 | Every API element is a **`prove` HTTP scenario** (full-body goldens); every calculation or decision element is a **`prove` data document** (`**cases of:**` + `**expected:**`, executed by a run block). No element is specified by a prose table that `prove` cannot execute | operator instruction |
| D11 | Browsing is **three UI views, not one**: `catalog` (listing), `search` (query results), `details` (PDP). This supersedes D2's PDP-only scope; the category and query-result captures return from detached to in-scope, and the knowledge base's 25 facet/listing rules apply | operator instruction 2026-12-03 |
| D12 | **No backward compatibility.** Existing slice and service integrations may be refactored to fit the new data model — the shared `offer/` and `delivery/` packages, the basket and checkout offer ports, and the shopping→fulfilment contract all move if the model requires it | operator instruction 2026-12-03 |
| D13 | The exposed API is **three elements, one per view**: `catalog-api`, `search-api`, `offer-api`, each with its own `prove` scenario | Q23 |
| D14 | This spec owns **L1 only** — the quoted ETA the customer reads on the page. **L2** (the promised delivery date, which exists only after order confirmation) belongs to the order and fulfilment slices and stays deferred there ([#121](https://github.com/michal-michaluk/ecommerce-eval/issues/121)). Reason: L2 cannot be promised before an order exists, and the knowledge base names merging L1 into L2 "the most expensive modelling error in this area" (`materials/kb/promise-vs-reality.md:3`) | Q16 |
| D15 | **An undefined delivery date is a valid answer.** The estimate may be `unknown` for any offer, and a page that cannot state a date states nothing rather than a guess — including `outOfStock`, where stock is the delay. No view invents a date to fill the space | Q24 |
| D16 | Estimate granularity is a **calendar date** (not an hour window, not a working-day count) | Q6 |
| D17 | Commitment quantile is **p50** — the knowledge base's default when nothing is said (`estimation-model.md:46`, `open-decisions.md:31`). Operator said "cool", which is not a decision; recorded as an assumption to confirm or overrule | Q7 |
| D18 | The estimate **returns its computation**, not just the date: dispatch day, transit days and the calendar used. The front end may render only the date | Q8 |
| D19 | **No horizon cap** — a promise is produced however far it lands | Q9 |
| D20 | When no date exists the answer carries a **named reason**: `OUT_OF_STOCK` · `UNAVAILABLE` · `CUSTOM_ORDER` · `NO_LEG_DATA` · `NO_CUTOFF_CONFIGURED` | Q10 |
| D21 | Out-of-stock travels **per shipment as the reason**; the item view may annotate the blocked line as the cause | Q11 |
| D22 | The estimate is **per shipment**; there is no basket-level max or min | Q12 |
| D23 | The **delivery-time-configuration is modelled in scope** — cut-off per warehouse × carrier × service, transit per lane, working-day calendar. **Populating it from authoritative sources is out of scope**; the elements ship seeded example data (`prototypes/leg-data.prove.md`) | Q13, Q14 |
| D24 | The simulated provider is **one logic-free container** — `prototypes/mock/mock.js`, the goldens' bodies verbatim, on `8090` — deployed beside shopping as Deployment+Service `mock-provider` through `run-apps`' manifests. No Gradle module, no `services/*` entry, no jib image (Q1) | plan Q1 |
| D25 | The provider also answers **`GET /catalog/{categoryId}` and `GET /search`**, because elements 05/10/11 render result sets nothing produced; its offer object carries `stock{units}`, the field D9 keeps off the page and the one a basket's availability decision reads once that decision shares the one offer read; the basket reads its own `OfferRecord` today, so the field has no production consumer yet (C14). D9 stays intact: no count crosses the PDP wire. Result-set answers carry `total`, `facets[]`, `items[]` only — `page_size` and `pages` are ours (Q2) | plan Q2 |
| D26 | `confirm_at` is a **probe parameter on the offer and basket reads**, honoured only behind `browsing.estimate.confirm-at-probe`; element 07 already takes the confirmation instant as an input, so no business rule is added and every date golden becomes deterministic (Q3) | plan Q3 |
| D27 | The PDP quotes the configuration's `default_lane`, which is seeded as **`{DPD, smart}`** (cut-off 18:00) — matching `kup do 18:00` and `free_when: SMART` in the capture and in the offer golden. Element 07's cases name `standard` explicitly and are unchanged (Q4) | plan Q4 |
| D28 | The offer route **never creates a basket implicitly**: the cold add-to-basket is `GET /baskets` then `PATCH /baskets/{id}/items/{offerId}`, and the basket's D29 auto-create stays the only basket origin (Q5) | plan Q5 |
| D29 | Open issue [#157](https://github.com/michal-michaluk/ecommerce-eval/issues/157) (`refactor wave 2`) is **absorbed by element 13's nodes** — adapters land next to their value-object packages in the same change, and #157 closes with this plan rather than being done twice (Q6) | plan Q6 |

**D12 unlocks exactly three things** — and costs these, by name: one shared offer model instead of two drifted read shapes (`basket/OfferRecord` vs `offer/OfferSnapshot`); one estimate type that all three slices may name, instead of the estimate calculation trapped inside `basket/`; one HTTP read replacing two fixtures. The bill: `BasketDeliveryEstimateTest` (23 tests), `BasketConfigurationTest:76`, `BasketHandoverTest:233,320`, `BasketContentTest:42,63,121`, `BasketControllerTest:99,106`, 13 `deliveryEstimate` goldens in `docs/specs/basket/prototypes/basket-api.prove.md`, `prove-local.sh:234-235`, and the ArchUnit slice rules that today keep the estimate inside `basket` — `services/shopping/src/test/java/shop/shopping/ArchitectureTest.java:63-140`.

**D11 consequence, stated once:** S2 (listing, facets, sort, pagination, result count, zero-result as 404) is inside this spec again. That is roughly double the UI surface and brings the only published rule set the knowledge base carries verbatim — `catalog/presentation/listing-and-facets.md:13-24` (crawl and pagination), `:46-63` (facet qualities), `:70-74` (apply vs interactive), `:104-115` (infinite scroll limits).

## Evidence behind D6 (code, read 2026-12-03)

| # | Fact | Where |
| --- | --- | --- |
| E1 | the service declares itself slice-structured | `services/shopping/AGENTS.md:4` |
| E2 | sibling slices already exist as sub-packages: `basket`, `checkout`, `offer`, `delivery`, `customer`, `money`, `order`, `payment`, `handover`, `error`, `mediators`, `tools` | `services/shopping/src/main/java/shop/shopping/` |
| E3 | the offer read types the PDP needs are already there | `offer/OfferSnapshot.java`, `offer/OfferRecord.java`, `offer/OfferObservation.java`, `offer/Availability.java`, `offer/LastKnown.java` |
| E4 | the estimate's value objects are already there, shared by basket and checkout | `delivery/Estimate.java`, `delivery/DeliveryRates.java`, `delivery/DeliveryMethod.java` |
| E5 | the deferred algorithm is a `basket` type keeping element 05's shape | `basket/BasketDeliveryEstimate.java` |
| E6 | no `browsing` package exists yet | package listing above |
| E7 | the browsing slice is already the assumed owner of the offer read's HTTP shape | `docs/specs/basket/log.md:53` (D13), `docs/specs/basket/index.md:100` |
| E8 | catalog draws one `Shopping` system for all three slices | `docs/specs/catalog/spec.md:102` |
| E9 | epic #2 is titled "shopping — browsing, basket, checkout" | `docs/specs/basket/log.md:7` (F3) |

## Open questions

Delivery estimate (carried from `delivery/transit-time/open-decisions.md:9-18`):

| ID | KB id | Question |
| --- | --- | --- |
| Q6 | D1 | granularity — calendar date · date + hour window · working-day count |
| Q7 | D2 | commitment quantile — p50 · p90 · two numbers |
| Q8 | D3 | cut-off owner — warehouse × carrier × service · per delivery point · global |
| Q9 | D4 | horizon cap — none · cap at N working days · cap + block |
| Q10 | D5 | no estimate computable — show nothing · range · carrier claim verbatim |
| Q11 | D6 | out-of-stock item — flag the line · push its shipment · split the shipment |
| Q12 | D7 | multi-seller basket — max · per shipment · min |
| Q13 | D8–D10 | holiday calendar source · weekend-operation default · free-delivery threshold ↔ time coupling — decide now or leave as tuning config |
| Q14 | M4 | with no order history — transit time as per-lane configuration, or `unknown` until real data exists |

PDP:

| ID | Question |
| --- | --- |
| Q15 | the charge capture's `Zamów zestaw w jednej przesyłce` block (set of 4 items, 166,47 zł) has no KB term — name it here, or detach it |
| Q16 | the estimate on the PDP is currently L1 only (`kup do 18:00` + "jutro"); does this spec also own L2 (the date promised after confirmation), which today lives nowhere |

## Step 2 — goals, actors, capabilities, properties (accepted)

- **We build:** the category listing, the query results, the offer detail page, and the delivery estimate all three show.
- **For whom:** the customer — guest or signed in.
- **Because:** the basket shows a range fixed by decision (`now + 2 … now + 4`, D36/D58), not by measurement, and there is no PDP at all: catalog publishes the offer and nothing renders it.
- **Success looks like:** no number is asserted — the materials contain no baseline. DoV rows will be hypotheses with "baseline absent", never invented percentages (basket R10 pattern).

### Actors — names fixed for the rest of the spec

| Actor | Role |
| --- | --- |
| **Customer** | views the PDP, selects a variant, reads the estimate |
| **Catalog** | system upstream — publishes offer versions, prices, availability start |
| **Warehouse** | external — stock per location; the only source of *how many* |
| **Carrier** | external — owns the L3 leg and its transit claim |
| **Shopping** | ours — owns the promise: cut-off, dispatch day, quantile (D6, D7) |

### Capabilities

1. `ViewOffer` — identity: title, brand, condition, breadcrumb, offer number
2. `ViewVariants` / `SelectVariant` — variant attributes, selected value, other-options indication
3. `ViewMedia` — gallery, main image
4. `ViewPrice` — price, price badges, prior price, lowest price in 30 days, cashback, deferred payment
5. `ViewAvailability` — availability state only: `available` / `outOfStock` / `unavailable` (D9); no stock count on the wire, no quantity cap from stock
6. `DeliveryEstimate` — quoted ETA: day, cut-off, cost, free-when; and the estimate itself
7. `ViewSeller` — seller, account type, recommendation percent
8. `ViewRatings` — average, ratings and reviews counts, distribution, most helpful review
9. `ViewParameters` — parameter table
10. `ViewOtherSellers` — `offerCount`, cheapest new, cheapest outlet, fastest
11. `BasketHandoff` — add to basket; boundary only (S6, owned by the basket slice)

### Properties

- Read-dominant; no stock reservation on any read.
- PLN, 2 decimals, `pl-PL`; business date in `Europe/Warsaw`.
- The estimate never borrows a carrier claim as our promise (L3 ≠ L2, `promise-vs-reality.md:7-15`).
- The PDP must-have set is an acceptance contract, quoted from `product-detail-presentation.md:125-129`.
- Missing configuration answers `unknown`, never a guessed number — the basket's D7/D58 pattern.
- Browsing adds no deployable: same service, same database, same token realm as basket and checkout (D6).

### Context — C4 level 1

```mermaid
C4Context
  title System Context — Shopping: product detail page and delivery estimate
  Person(customer, "Customer", "Views one offer, selects a variant, reads when it arrives")
  System(shopping, "Shopping", "PDP views and the delivery estimate; basket and checkout live in the same service and database")
  System_Ext(catalog, "Catalog", "Publishes offer versions, prices, availability start")
  System_Ext(warehouse, "Warehouse", "InvenTree — stock per location")
  System_Ext(carrier, "Carrier", "Owns the L3 leg and its transit claim")

  Rel(customer, shopping, "Views offer, selects variant, reads delivery estimate")
  Rel(shopping, catalog, "Reads published offer version, price, availability start")
  Rel(shopping, warehouse, "Reads stock per location")
  Rel(shopping, carrier, "Reads transit claim (L3)")
```

**Level 2, inside `Shopping`:** slices `browsing` (new — package `shop.shopping.browsing`), `basket` and `checkout` (both exist), over shared value-object packages `offer/` and `delivery/`; shared kernel `money/`, `customer/`, `error/`, `mediators/`, `tools/` unchanged. No slice type crosses a slice boundary.

## Step 3 — what we already have (accepted, delegated exploration 2026-12-03)

### Reuse as-is

| Thing | Where |
| --- | --- |
| slice machinery: 15 ArchUnit rules + 4 `structure.*` ids per slice, `contract.value-objects-only` | `services/shopping/src/test/java/shop/shopping/ArchitectureTest.java:63-140`, `basket/.sqt.yaml:77-101` |
| `Estimate(kind, from, to, source)` + `Kind`/`Source` + invariants | `delivery/Estimate.java:37-98` |
| the estimate entry `BasketDeliveryEstimate.estimate(Request(items, channel, now))`, no clock inside | `basket/BasketDeliveryEstimate.java:108,177` |
| one estimate per shipment, basket shows the latest `to` | `basket/ShipmentEstimates.java:57-63` |
| `unknown` renders `null`, never a guessed date | `basket/BasketContent.java:174` |
| one `Clock` bean, `Europe/Warsaw` day derivation | `AppConfiguration.java:32`, `BasketDeliveryEstimate.java:139-155` |
| `add to basket` hand-off | `basket/BasketItemsController.java:40`, `basket/BasketService.java:131` |
| auth: single `SCOPE_customer`, 401/403, one error advice | `Scopes.java:10`, `AppConfiguration.java:75-99`, `BasketErrorAdvice.java:75` |

### Must be built

| # | Missing | Why it bites |
| --- | --- | --- |
| B1 | `shop.shopping.browsing` package **and its boundary enforcement** (`browsing/.sqt.yaml`, ArchUnit rule fields) | D6 says slice; nothing enforces it |
| B2 | PDP route — no `GET /offers/{id}` exists; everything else is `denyAll` | `AppConfiguration.java:62` |
| B3 | a browsing-owned offer read — both existing ports are package-private and slice-owned | `basket/OfferCatalog.java:36`, `checkout/OfferSnapshotRead.java` |
| B4 | real estimate body — `estimated()` is `today+2 … today+4`; `Source.observed` is produced by no code | `BasketDeliveryEstimate.java:139-143`, `Estimate.java:60` |
| B5 | cut-off, dispatch day, working-day and holiday calendar, quantile, per-lane transit, per-shipment variance | absent everywhere in `services/*` |
| B6 | a PDP wire shape for the quoted ETA — day + cut-off + cost in one type; today cost is in `DeliveryRates`, days in `Estimate` | `delivery/DeliveryRates.java:50` |

### Absent upstream — dissolved by D8, recorded as found

| PDP capability | Real upstream on 2026-12-03 |
| --- | --- |
| seller (account type, recommendation %) | fixture constant only — `FixtureOfferCatalog.java:44` |
| variants / `SelectVariant` | no variant type anywhere in the repository |
| ratings | deferred out of catalog — `docs/specs/catalog/spec.md:53` |
| other sellers | deferred — `docs/specs/catalog/spec.md:192` |
| parameters table | `OfferDescription` carries 6 flat fields, no key/value |
| stock count | collapsed to `someLeft()` — `offer/OfferObservation.java:49`; warehouse reachable only inside `services/fulfillment` |
| brand, condition, breadcrumb, offer number | zero occurrences in `services/shopping` |
| catalog read endpoint | none — `services/catalog/src/main/java` is 11 files, no controller |
| transit days, cut-off hours | no occurrence in any service; `CollectionRequest` has no timeslot — `kernel/CollectionRequest.java:12` |

### Cost of B4, measured

Changing the algorithm breaks, by name: `BasketDeliveryEstimateTest` (23 tests), `BasketConfigurationTest:76`, `BasketHandoverTest:233,320`, `BasketContentTest:42,63,121`, `BasketControllerTest:99,106`, and 13 `deliveryEstimate` goldens in `docs/specs/basket/prototypes/basket-api.prove.md` plus `prove-local.sh:234-235`. The spec fixes the shape; `plan` schedules the golden rewrite.

### What D8 changes about this report

Every "absent upstream" row becomes mock data behind the simulated provider, so the PDP is buildable without catalog or a carrier. What the simulation must NOT do: invent a number the shop would be bound to. Mock leg data is a **seeded, named** dataset for calculation and tests — its values are configuration, never a claim about Polish carriers.

## Elements (Step 4, accepted)

| # | Element | Type | File | Artifact |
| --- | --- | --- | --- | --- |
| 01 | `catalog-view` | UI view (Customer) | `01-catalog-view.md` | storybook prototype + wire golden |
| 02 | `search-view` | UI view (Customer) | `02-search-view.md` | storybook prototype + wire golden |
| 03 | `offer-detail-view` | UI view (Customer) | `03-offer-detail-view.md` | storybook prototype + wire golden |
| 04 | `offer-content` | business concept | `04-offer-content.md` | concept + rules |
| 05 | `result-set` | business concept | `05-result-set.md` | concept + rules |
| 06 | `quoted-eta` | business concept | `06-quoted-eta.md` | concept + rules |
| 07 | `delivery-estimate` | calculation | `07-delivery-estimate.md` | prove data document |
| 08 | `leg-data` | business concept | `08-leg-data.md` | seeded dataset |
| 09 | `mock-provider` | existing external API we consume | `09-mock-provider.md` | prove HTTP scenario |
| 10 | `catalog-api` | new external API we expose | `10-catalog-api.md` | prove HTTP scenario |
| 11 | `search-api` | new external API we expose | `11-search-api.md` | prove HTTP scenario |
| 12 | `offer-api` | new external API we expose | `12-offer-api.md` | prove HTTP scenario |
| 13 | `slice-integration-refactor` | simple change | `13-slice-integration-refactor.md` | change list under D12 |
| 14 | `browsing-slice-boundaries` | simple change | `14-browsing-slice-boundaries.md` | package + rules |
| 15 | `basket-handoff` | simple change | `15-basket-handoff.md` | reuse + delegation |

Element order is the Step-4 order; every element file is landed verbatim on acceptance.

**Register deviation, stated once:** registers live in this `spec.md` (§Decisions, §Open questions) as in `docs/specs/catalog/spec.md`, not in a separate `log.md` as in `basket`/`checkout`. One entry document, one register — no second statement of a decision.

## Prove Definition of Done

Every row is executable; nothing here is checked by reading.

| ID | Done when | Proves |
| --- | --- | --- |
| DoD1 | `prove validate prototypes/offer-content.prove.md` exits 0 and `prove cases` prints 21 cases whose `expected` state/result/event match | element 04 |
| DoD2 | `prove validate prototypes/result-set.prove.md` exits 0 and prints 21 cases; a zero-result combination answers `404` | element 05 |
| DoD3 | `prove validate prototypes/quoted-eta.prove.md` exits 0 and prints 15 cases; no case shows a line without a date | element 06 |
| DoD4 | `prove validate prototypes/delivery-estimate.prove.md` exits 0 and prints 20 cases; every absent date carries one of the five reasons | element 07 |
| DoD5 | `prove explain prototypes/{catalog,search,offer}-api.prove.md --config prototypes/prove.yaml --env local` resolves **5 / 4 / 4** steps with the statuses the element files list | elements 10–12 |
| DoD6 | `prove explain prototypes/mock-provider.prove.md …` resolves **8** steps, including the out-of-stock offer, the unconfigured country and the empty query | element 09 |
| DoD7 | `node verify-storybook.frames.cjs http://localhost:6014 --flow flows.json` prints `QUALITY GATE PASSED` over 9 stories and 4 flows | elements 01–03 |
| DoD8 | `prove run` against a live service answers every step of DoD4–DoD6 green — **not yet possible**: no mock listens on `8090` until implementation | elements 07, 09–12 |
| DoD9 | The basket's 13 `deliveryEstimate` goldens are rewritten in the same change that replaces `today+2 … today+4`, and the basket route accepts the same `confirm_at` probe as the offer route (D26) | element 13 |

DoD8 is the row that keeps this spec honest: the prove documents are authored and statically clean, but
nothing has executed against a running service yet.

## Prove Definition of Value

No material states a baseline, so every target is a hypothesis with "baseline absent" (basket R10).

| ID | Target | Status |
| --- | --- | --- |
| DoV1 | A customer sees a computed date instead of a configured 2–4 day range | baseline absent |
| DoV2 | Every absent date names a reason, so support stops guessing | baseline absent |
| DoV3 | The PDP shows price and delivery from one read, not two | baseline absent |
| DoV4 | Promise accuracy becomes measurable (`on-time rate per promise offset`, `inputs-and-data-sources.md:57`) once real orders exist | not measurable in this increment |

## Session concluded — 2026-12-03

**Accepted.** The specification is complete and closed; nothing in it is implemented.

| Exit state | |
| --- | --- |
| Session ticket | [#167](https://github.com/michal-michaluk/ecommerce-eval/issues/167) closed **done** |
| Element issues | #168–#182, one per element, parent #167 |
| Estimate implementation | [#71](https://github.com/michal-michaluk/ecommerce-eval/issues/71) stays open — it is the code, not this spec |
| Folder | committed `aec276b` on `feat/browsing-delivery-spec`; PR [#183](https://github.com/michal-michaluk/ecommerce-eval/pull/183) → `main` |
| Servers | board (4479) and gallery (6014) stopped at close; board file flushed with 48 elements |

**What is proven, and how:** DoD1–DoD7 are commands and they pass. **DoD8 does not pass and cannot yet** —
`prove run` has never executed against a running service, because no mock listens on `8090` until
implementation. **DoV1–DoV4 carry no baseline**, so no value claim is made.

**Carried into implementation, stated rather than forgotten:** D17 assumed as **p50** because "cool" is not
a decision · the set block deferred to its own spec (Q15) · L2 deferred to the order slices (D14) · the
basket's 13 `deliveryEstimate` goldens must be rewritten in the same change that replaces the configured
range (DoD9) · the capture's `1 z 6` and its 1945+47+8+1 = 2001 subcategory sum are recorded as session
artefacts, not rules.

## Spec Corrections Applied during Plan — 2026-12-03

Answers to the plan session's Q1–Q6 landed as decisions D24–D29; the artifacts that own each fact were
corrected here, not in `plan.md`.

| # | Correction | Owning artifact | Why |
| --- | --- | --- | --- |
| C1 | `items` in the catalog golden is a count, `item_count`; `items[]` stays the result-item array (element 05) | `prototypes/catalog-api.prove.md` step 1 | F1 — one name per fact |
| C2 | `default_lane` and `default_delivery_zone` added to the configuration's declared shape (they were served by the mock and read by element 07 without being declared) | `08-leg-data.md` §Shape | F2 |
| C3 | Seeded `default_lane` is `{DPD, smart}` in both the data document and the provider golden | `prototypes/leg-data.prove.md`, `prototypes/mock-provider.prove.md` step 4 | D27 |
| C4 | Provider gains `GET /catalog/{categoryId}` and `GET /search`, gains `stock{units}` on the offer object, and its gate is 8 steps | `09-mock-provider.md`, `prototypes/mock-provider.prove.md` steps 1–2 and 6–8, DoD6 | D25 |
| C5 | Provider ownership and runtime stated: one logic-free container on `8090`, deployed as `mock-provider` | `09-mock-provider.md` §"Runtime and owner" | D24 |
| C6 | `confirm_at` probe parameter on the offer route, with its configuration flag and why a moving golden is not a proof | `12-offer-api.md` step 1 + RULE-4, `prototypes/offer-api.prove.md` step 1 | D26 |
| C7 | The basket route takes the same probe; DoD9 names it | DoD9 row | D26 |
| C8 | Implicit basket creation refused by decision, not left open to `plan` | `15-basket-handoff.md` §"The one behaviour a PDP must know" | D28 |
| C9 | The service's refusal envelope is `{ "error": "<CODE>", … }`, not `{ "code": … }` — the basket's 48 landed steps and their tests assert it, and one vocabulary serves all three slices; `OFFER_NOT_FOUND` names the offer as `offerId`, as the basket already does. The **provider's own** refusals keep `code` (element 09), because the provider is not our service | `14-browsing-slice-boundaries.md` RULE-4, `prototypes/{catalog,search,offer}-api.prove.md` | implementation found the divergence: the goldens were authored against an envelope the service never had |
| C10 | `item_count` states the rows this page carries, so the catalog golden asserts `2` — the seed's page — while `total 2000` and the configured `page_size 60` still yield `pages 34`. A count that disagrees with the rows it counts is the bug the two fields exist to catch | `prototypes/catalog-api.prove.md` step 1 | element 05 RULE-1 invariant kept, the golden corrected instead |
| C11 | The shared offer model gains `identity.product_number`: **optional**, provider-stated, and never derived from the offer number. The mock's offer documents carry it for the two offers the checkout contract reads, `browsing`'s adapter maps `product_number` and nothing else, and a checkout line falls back to the offer number only when the provider stated none — that fallback is the line's rule (`08-checkout-repricing.md` §Output), never the model's. Prices are the PLN text element 04 defines, one fine unit being a tenth of a grosz: `99,89` is `99890` | `04-offer-content.md` §Fields · `09-mock-provider.md` §Contract · `prototypes/mock/seed.json` · checkout `14-offer-price-read.md` §Port and §Fixture adapter · checkout `08-checkout-repricing.md` §Output · checkout `log.md` D61 | the checkout goldens assert `productNumber: "75423"`/`"75375"`, which only the retired checkout fixture seeded; element 04 stated no such field and the mock served neither offer. **No golden names `OF-1001`/`OF-1002`**, so the wire field is pinned by the model's field table and by `ProviderOfferReadTest` instead of by a step — adding that step is an owner's decision, not this correction's (a golden is a contract change) |
| C12 | Goldens are **whole bodies**: `prove` 1.0.0 compares key sets in both directions, so "a golden may assert a subset" was unimplementable; the six route steps were rewritten as complete bodies grounded in the provider goldens and element 05/10/11, and element 10 RULE-1 says so | `prototypes/{catalog,search,offer}-api.prove.md`, `10-catalog-api.md` RULE-1 | D10 already said "full-body goldens"; the element wording contradicted the tool |
| C13 | Element 13 RULE-1 and changes 1 and 3 are **half executed**, and this register says so instead of leaving RULE-1's "one type, a second is the defect" to be read as done. The checkout's `OfferSnapshot` read is retired; the basket still reads its own `OfferRecord` through `basket/OfferCatalog` and `FixtureOfferCatalog`, over the `basket.offer-fixture` seed and a per-read stock-answer sequence, whole-read fault profiles and a read ledger the provider does not carry. Nothing here re-points it: that is element 13 change 3's remainder, and it waits on a decision about the sequence, not on a port | `13-slice-integration-refactor.md` changes 1 and 3 + RULE-1; `plan.md:60`, whose premise that `checkout/` held the last consumer is corrected in the same edit | the branch review (#204, HIGH) found two live read shapes and two live ports behind a RULE-1 that names one each; the code's own `offer/OfferContentRead` javadoc already states the deferral, the spec did not |
| C14 | D25's stated reason for `stock{units}` — "so the one offer read still feeds the basket's availability decision" — is **withdrawn; the field stays**. It is the provider's own object (element 09 §Contract, C4) and the count the shared read will feed that decision with once it moves (C13), but **no production code reads it today**: `OfferAvailabilityDecision` reads the basket's own `OfferObservation.Stock`, and `OfferContent.stock()`/`OfferStock.someLeft()` are read by two tests only | `spec.md` D25, `09-mock-provider.md` RULE-7, the javadoc of `offer/OfferContent`, `offer/OfferStock` and `offer/OfferContentRead` | the review (#204, HIGH) proved the caller D25 names does not exist; a justification naming a caller the branch does not have is the overclaim a register must not carry, and deleting the field instead would tear the provider contract C4 pins and the wire the real integration must satisfy |

**Recorded, not corrected (harness facts the plan must obey):** `prove validate prototypes/*.prove.md` exits 3
through `leg-data.prove.md` (`scenario.no_steps`, by design — gates name the eight documents); a document's
own `**vars:**` outranks `prove.yaml`, so the config's value is dead for every document and the runner must
pass `--var base_url` per target (`8082` for the three route documents, `8090` for the provider); the
estimate's fixed range is pinned in four places (code, `application.yml:44-47`,
`k8s/base/configmap.yaml:41-44`, `prove-local.sh:234-235`), not only in the goldens DoD9 names.
