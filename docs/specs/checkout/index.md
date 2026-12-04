# checkout — shopping checkout

## Goal

- **We build:** the checkout slice of the shopping service — from the basket's handover to an immutable order accepted by fulfilment.
- **For whom:** the logged-in `Customer` who has selected basket content and proceeds to delivery and payment.
- **Because:** the purchase becomes a company obligation only after a guarded action validates delivery, recipient and invoicing data (seg 85–91, board `checkout process`).
- **Success looks like:** every completed entry produces exactly one order accepted by fulfilment, and every invalid combination is refused before an order exists. No baseline, target or volume number exists in any material, so every DoV row is a hypothesis stating "baseline absent".

## Capabilities

1. `CheckoutHandoverIntake` — accept the in-process handover keyed by `basketId`, refuse a stale `revision`, replay on equal digest (exists: `CheckoutService`).
2. `CheckoutRepricing` — re-price the handover lines and report the difference (basket D31, HAND-5).
3. `DeliveryMethodOptions` — the delivered set of delivery methods a customer may choose from (configured list, D3, D10).
4. `DeliveryMethodsPolicy` — decide which configured method is feasible for this basket content (seg 79: a pickup point cannot take a washing machine).
5. `DeliveryChoice` — the selected method with its location, point or address.
6. `RecipientData` — recipient address and phone, owned by checkout and reused on the next visit (D14); invoice flag plus `buyerName`/`nip` (D12).
7. `PaymentConfirmation` — port with a fake implementation, producing the payment data the order carries (D15).
8. `CheckoutGuard` — the terminal decision: choices feasible for the content **and** data complete, otherwise refused (seg 86–91).
9. `OrderComposition` — the immutable order content in fulfilment's shape: `lines(productNumber,name,quantity)`, `delivery`, `payment`, `invoicing`, `placedAt`, `orderHash`.
10. `OrderHandover` — `POST /orders` with `SCOPE_shopping-service`; `201 processingId+state:pending`, `200 duplicate` (D13).
11. `CheckoutView` — the `Dostawa i płatność` page: recipient, shipment, delivery, summary, `KUPUJĘ I PŁACĘ`.
12. `OrderConfirmationView` — the screen that exists only after the order does (D18).
13. `CustomerDataRead` — CRM address, history and contact write behind a port (D11, D14).
14. `OfferPriceRead` — the current offer snapshot that re-pricing reads, through the slice's own port.
15. `BasketArchiving` — `ordered` archives the customer's basket through a `kernel` port (D23).

## Properties

- Guarded action: nothing crosses to fulfilment unless the guard, the re-pricing and the payment confirmation all pass (seg 86–91).
- Once created the order is immutable; changes after it are manual and outside the system (seg 98–108).
- Exactly one order per handover; a repeat of the same handover returns the same checkout (digest replay, exists).
- Prices stay in checkout — fulfilment carries no money (fulfilment D5). The chosen delivery method's price replaces the handover's `totals.delivery` and the delta is the reported difference (D16).
- PLN, 2 decimals, `pl-PL`; `long amount` in tenths of a grosz (basket D34).
- The checkout states and the basket-archiving rule are D25 and D23; element 03 owns both. No stock reservation.
- Synchronous HTTP to fulfilment, no broker (fulfilment D9) — the call blocks the customer's request.
- Correctness over availability: no SLO exists in any material, so none is claimed.

## Context

```mermaid
C4Context
  title System Context — shopping checkout

  Person(customer, "Customer", "Logged-in shopper with selected basket content")

  System(shopping, "Shopping service", "New slice checkout beside the specified slice basket")

  System_Ext(fulfilment, "Fulfilment", "Order intake: immutable order, pick list, parcels, carrier states")
  System_Ext(catalog, "Catalog", "Offer snapshot, current price, availability")
  System_Ext(crm, "CRM", "Customer address, contact data, order history")
  System_Ext(idp, "Identity Provider", "Keycloak — bearer token, customer scope")

  Rel(customer, shopping, "Opens checkout, picks delivery, gives recipient and invoice data, confirms and pays")
  Rel(shopping, catalog, "Reads the offer snapshot and current price to re-price the handover")
  Rel(shopping, fulfilment, "Posts the immutable order — ordered; receives processingId and state")
  Rel(shopping, crm, "Reads address and history, writes contact data, reports the order")
  Rel(shopping, idp, "Validates the bearer token")
```

Names fixed for the rest of the spec: `Customer`, `Shopping service`, `Checkout` (slice), `Fulfilment`, `Catalog`, `CRM`, `Identity Provider`.

Deliberately absent at this level: `Warehouse` — checkout reserves nothing and the delivery estimate arrives inside the handover (basket R6, D33); `Payment provider` — out of scope (D2), a fake confirmation sits behind the port (D15); `Carrier`/`DHL` — fulfilment's boundary (seg 109+).

### Current code (Step 3)

| Area | Status | Where | Reuse |
|---|---|---|---|
| Handover receipt: stale-revision refusal, digest replay, `CO-<8hex>` id | exists fully | `services/shopping/src/main/java/shop/shopping/checkout/CheckoutService.java:45-66`; `.../test/.../checkout/CheckoutServiceTest.java:28-93` | as-is |
| Handover payload + canonical digest `basket-handover-v3` | exists fully | `kernel/Handover.java:43,61,82,113` | as-is |
| Shared `kernel` types (`Money`, `Availability`, `Estimate`, `HandoverRefusal`) | exists fully | `kernel/*.java` | as-is |
| Slice wiring: security chain, route matrix + `denyAll`, error advice, JSON, JSONB + Liquibase | exists fully | `AppConfiguration.java:34-88`, `BasketErrorAdvice.java:54-71`, `application.yml:10-19` | as-is |
| ArchUnit `checkout` slice rules (six rules + isolation) | exists fully | `ArchitectureTest.java:39,70-91,112-120` | extend |
| Checkout HTTP route | **missing** — no checkout route in the matrix | `AppConfiguration.java:64-78` | build new |
| Checkout aggregate, persistence, order creation | **missing** | `checkout/package-info.java:5-8` | build new |
| Payment / delivery / invoicing types | **missing** in shopping; the fulfilment shapes to match are `Payment(methodCode)`, `Delivery(methodCode, location)`, `DeliveryLocation(kind, pointId|address)`, `Invoicing(buyerName, nip, address)` | `services/fulfillment/src/main/java/shop/fulfillment/kernel/Payment.java:10`, `Delivery.java:8`, `DeliveryLocation.java:13`, `Invoicing.java:11` | build new, shape fixed |
| Outbound HTTP client to fulfilment | **missing** — no `RestClient`/`WebClient` anywhere in shopping | only `basket/OfferCatalog.java:34` + fixture | build new (port + adapter) |
| Re-read for re-pricing (basket D31) | partial | `basket/OfferCatalog.java:34`, `basket/FixtureOfferCatalog.java:39` | new port — a slice never depends on another slice |
| Customer identity from the token | exists fully | `basket/Caller.java:36-38`, `Scopes.java:10` | as-is |
| CRM (`getCustomerData`, `updateCustomerData`, `ordered`) | **missing** — 0 hits in `services/shopping/src` | — | build new (port + fixture, D11) |
| Catalogue live price on demand | **missing** — no controller in `services/catalog/src/main`; prices reach consumers only as `catalog.offer.events.v1` | `docs/specs/catalog/13-shopping-events.md:36-66` | constraint — re-price only through an in-process read |

## Strategic architecture

Not applicable — the operator deliberately skipped initialising `docs/adr/01-strategic-software-architecture.md` (D6), the same call basket took (basket D12). The architecture instructions this spec follows are the codebase's own: `docs/arch/microservice-java-spring/code-structure.md` and `adding-a-bounded-context.md`.

## Scope

**In scope** — the fifteen elements in §Elements, i.e. every capability 1–15 above plus the three consumed integrations and the intake change that carry them. Elements 01 and 02 are delivered as their wire contract plus the Storybook prototype that already exists; this repository carries no frontend, so no view code is built (D41).

**Deferred** (detached, one issue each):

- Payment methods, their choice and any provider charge (D2) — [#118](https://github.com/michal-michaluk/ecommerce-eval/issues/118).
- Discounts, coupon or gift-card entry, Smart! Monety (D5) — [#119](https://github.com/michal-michaluk/ecommerce-eval/issues/119).
- Carrier and pickup-point integration (D3) — [#120](https://github.com/michal-michaluk/ecommerce-eval/issues/120).
- Several recipient addresses per customer, and a delivery-date promise more precise than the handover's estimate — [#121](https://github.com/michal-michaluk/ecommerce-eval/issues/121).

**Out of scope** — fulfilment internals (order processing, pick list, parcels, carrier states), catalogue internals (description, offer, pricing policy), basket internals, warehouse reservations, and any change to a spec that is already implemented.

## Elements

| # | Element | Type | File | Issue |
|---|---|---|---|---|
| 1 | Checkout view | UI view | [01-checkout-view.md](01-checkout-view.md) | [#103](https://github.com/michal-michaluk/ecommerce-eval/issues/103) |
| 2 | Order confirmation | UI view | [02-order-confirmation.md](02-order-confirmation.md) | [#104](https://github.com/michal-michaluk/ecommerce-eval/issues/104) |
| 3 | CheckoutProcess | business concept — process | [03-checkout-process.md](03-checkout-process.md) | [#105](https://github.com/michal-michaluk/ecommerce-eval/issues/105) |
| 4 | DeliveryMethod | business concept | [04-delivery-method.md](04-delivery-method.md) | [#106](https://github.com/michal-michaluk/ecommerce-eval/issues/106) |
| 5 | Recipient | business concept | [05-recipient.md](05-recipient.md) | [#107](https://github.com/michal-michaluk/ecommerce-eval/issues/107) |
| 6 | Order | business concept | [06-order.md](06-order.md) | [#108](https://github.com/michal-michaluk/ecommerce-eval/issues/108) |
| 7 | PaymentConfirmation | business concept + port | [07-payment-confirmation.md](07-payment-confirmation.md) | [#109](https://github.com/michal-michaluk/ecommerce-eval/issues/109) |
| 8 | CheckoutRepricing | calculation | [08-checkout-repricing.md](08-checkout-repricing.md) | [#110](https://github.com/michal-michaluk/ecommerce-eval/issues/110) |
| 9 | DeliveryMethodsPolicy | decision | [09-delivery-methods-policy.md](09-delivery-methods-policy.md) | [#111](https://github.com/michal-michaluk/ecommerce-eval/issues/111) |
| 10 | CheckoutGuard | decision | [10-checkout-guard.md](10-checkout-guard.md) | [#112](https://github.com/michal-michaluk/ecommerce-eval/issues/112) |
| 11 | Checkout HTTP API | new API exposed | [11-checkout-http-api.md](11-checkout-http-api.md) | [#113](https://github.com/michal-michaluk/ecommerce-eval/issues/113) |
| 12 | Order handover | integration — existing API consumed | [12-order-handover.md](12-order-handover.md) | [#114](https://github.com/michal-michaluk/ecommerce-eval/issues/114) |
| 13 | CRM customer data | integration — existing API consumed | [13-crm-customer-data.md](13-crm-customer-data.md) | [#115](https://github.com/michal-michaluk/ecommerce-eval/issues/115) |
| 14 | Offer price read | integration — existing API consumed | [14-offer-price-read.md](14-offer-price-read.md) | [#116](https://github.com/michal-michaluk/ecommerce-eval/issues/116) |
| 15 | Handover intake | simple change | [15-handover-intake.md](15-handover-intake.md) | [#117](https://github.com/michal-michaluk/ecommerce-eval/issues/117) |

One early proposal was rejected — see D25.

## Input materials

Visual board: `board.excalidraw` (in this folder) — every row below is attached to it, in this order.

| # | Source | Type | What it is | Use for | Status |
|---|---|---|---|---|---|
| 1 | `docs/raw/ecommerce-eventstorming.jpg` | diagram | board photograph, 5 lanes; checkout lane `checkout process`, boundary bars `basket-management → checkout-process` and `checkout-process → fulfilment`, magenta `crm` under the lane | actors, commands, events, read models, policies, boundaries | fact |
| 2 | `docs/raw/ecommerce-eventstorming.improved.srt` | transcript | timed subtitle file, 153 segments; checkout = segments 76–108 (authoritative per D8) | verbatim behaviour, the guarded action, order immutability, CRM role | fact |
| 3 | `docs/raw/ecommerce-eventstorming.md` | doc | narrative summary generated from #2 | cross-check only, never authority | fact |
| 4 | `docs/raw/checkout.png` | screenshot | Allegro `Dostawa i płatność`, full page, portrait 3832x5962: recipient + invoice checkbox, shipment `1 z 1`, chosen delivery with point and promise, deferred + standard payment groups, discounts block, summary with struck delivery price and savings, `KUPUJĘ I PŁACĘ` | UI view, display rules, price composition | fact |
| 5 | `docs/raw/materials/checkout.json` | data | field-by-field transcription of #4 (`checkout`, `pageFurniture`, `derivedChecks`, `notPresent`) | UI view, price composition, ambiguities | fact |
| 6 | `docs/specs/basket/09-checkout-handover.md` | spec | the inbound contract of this slice: in-process command keyed by `basketId`, payload `revision`/`selection[]`/`totals`/`deliveryEstimates[]`, `contentDigest`, HAND-1…HAND-6 | rule of record for the entry point | fact |
| 7 | `docs/specs/basket/log.md` | decision log | D31 re-price and report the difference, D32 in-process keyed by `basketId`, D33 blocked rows never cross, D35 stale revision refused, D41/D51 digest, D64 estimate outside the digest | binding on this slice | fact |
| 8 | `docs/specs/fulfillment/spec.md` | spec | fulfilment scope; D9 transport is HTTP not a broker; the order is immutable and carries no money | outbound boundary | fact |
| 9 | `docs/specs/fulfillment/11-fulfillment-http-api.md` | spec | `POST /orders` route and its scope table | outbound contract | fact |
| 10 | `docs/specs/fulfillment/12-order-handover.md` | spec | the `ordered` inbound contract: content, identity by `orderHash`, answers `201`/`200`/`422` | outbound payload | fact |
| 11 | `docs/arch/microservice-java-spring/code-structure.md` | doc | slice and `kernel` rules inside one microservice | patterns | fact |
| 12 | `docs/arch/microservice-java-spring/adding-a-bounded-context.md` | doc | scaffold checklist for a new slice | patterns | fact |
| — | `docs/raw/materials/eventstorming.json` | data | machine transcription of #1 | — | **rejected (D1)** |
| — | `docs/raw/materials/transcript.json` | data | machine transcription of #2 | — | **rejected (D8)** |
| 13 | payment provider contract | — | no PSP named anywhere; only method names on #4 | payment | **missing — out of scope (D2), fake confirmation instead (D15)** |
| 14 | delivery method catalogue, pickup-point source, delivery price rules | — | #1 and #2 carry one point (One Box) and two examples, no list and no price rule | delivery options | **missing — configured list only (D3)** |
| 15 | CRM API contract (`getCustomerData`, `updateCustomerData`, `ordered`) | — | board annotations only, no schema | customer data | **missing — port with fixture (D11)** |
| 16 | invoicing rules (NIP validation, VAT, invoice document) | — | #4 shows a checkbox and a helper sentence only | invoicing data | **missing — capture only (D12)** |

## Prove Definition of Done

Rows are the acceptance contract for the **implementation**; this spec stops at the specification. One row = one trigger + one observable expectation. `step <n>` means step *n* of `prototypes/checkout-api.prove.md`; `RP-n`, `I-n`, `G-n` mean the scenario tables of elements 08, 09, 10.

| # | Facet | Check (executable) | Expected |
|---|---|---|---|
| DoD1 | Artifact | `test -f` on all 15 targets of §Elements | exit `0`, fifteen files |
| DoD2 | Artifact | `prove validate prototypes/*.prove.md` | exit `0`, empty stdout |
| DoD3 | Artifact | `prove explain prototypes/checkout-api.prove.md --format json` | `status: success`, `24` steps |
| DoD4 | Artifact | `cd prototypes/.storybook && npm run build-storybook` | `storybook-static/index.json` holds `7` entries |
| DoD5 | Artifact | `cd prototypes/.storybook && node verify-storybook.frames.cjs <url> --flow flows.json` | `QUALITY GATE PASSED`, exit `0` |
| DoD6 | Contract | step 6 (read the open checkout) | `state: open`, `repricedTotals.productValue 164880`, `repricedTotals.totalWithDelivery 174870`, `paidTotal: null`, guard computed |
| DoD7 | Contract | step 12 (choose `ALLEGRO_ONE_BOX`) | `delivery 0`, `totalWithDelivery 164880`, `difference.delivery cheaper 9990`, total `cheaper 9990` (D16) |
| DoD8 | Contract | step 15 (recipient + invoicing saved) | `guard.ready: true`, `reasons: []` |
| DoD9 | Contract | step 16 (confirm) | `201`, `order.fulfilment.processingId OP-2026-0002`, `order.fulfilment.state pending`, `paidTotal 164880` (the step deliberately ignores `orderHash` and `placedAt`, so neither is asserted) |
| DoD10 | Contract | step 17 (confirm again) | `200`, `duplicate: true`, the same order reference, never a second order (element 03 RULE-12) |
| DoD11 | Contract | step 18 (read after the order) | `state: ordered`, `guard: {ready: true, reasons: []}`, the delivery options read-only (D27) |
| DoD12 | Contract | step 19 (basket after `ordered`) | the basket answers `archived` — `ordered` archives it through the kernel port (D23) |
| DoD13 | Failure | step 7 (confirm an unfinished checkout) | `422 CHECKOUT_NOT_READY` with `reasons[]` in element 10's order, and `missing[]` naming the blank components where the code has components (D37) |
| DoD14 | Failure | step 8 (confirm after a newer handover) | `409`, nothing changed, `revision` and totals untouched (element 03 RULE-5) |
| DoD15 | Failure | step 9 (confirm without a revision) | `400` — the command does not read as itself |
| DoD16 | Failure | step 10 (method the catalogue does not carry) | `422 DELIVERY_METHOD_UNKNOWN` (element 09 `METHOD_UNKNOWN`) |
| DoD17 | Failure | step 11 (point chosen without a `pointId`) | `422 DELIVERY_LOCATION_MISSING` (element 09 `LOCATION_REQUIRED`) |
| DoD18 | Failure | step 13 (invoice requested without a NIP) | `422 INVOICING_NIP_MISSING` (element 10 C4, D12) with `missing[]` (D37) |
| DoD19 | Failure | step 14 (recipient without a phone) | `400` |
| DoD20 | Failure | step 22 and step 23 | `401` and `403` (bare-status goldens; the empty body is element 11 §Route table's claim, not something these steps assert) |
| DoD21 | Failure | step 24 (a basket nobody handed over) | `404`, never `403` |
| DoD22a | Failure | payment port answers unavailable | `503 PAYMENT_UNAVAILABLE` |
| DoD22b | Failure | payment port declines | `422 PAYMENT_DECLINED` |
| DoD22c | Failure | the confirmed amount differs from the total | `422 PAYMENT_AMOUNT_MISMATCH` — exact equality in fine units, no rounding (D28); the example is `166880` against a `164880` total |
| DoD23 | Failure | a handover arriving on a `confirmed` checkout | kernel `CHECKOUT_FROZEN`; the row is byte-identical; the basket's route answers `422 CHECKOUT_FROZEN` (D29, D30, element 15 T7) |
| DoD24 | Contract | `RP1…RP9` as a table test | each row's `currentPrice`, `lineTotal`, `productValue`, `delivery`, `total` and three-part `difference` match element 08 |
| DoD25 | Contract | `I1…I12` as a table test | each row's verdict and reason code match element 09 |
| DoD26 | Contract | `G1…G16` as a table test | each row's `ready` and ordered `reasons[]` match element 10 |
| DoD27 | Contract | one order composed twice from identical content and `placedAt` | the same `orderHash`; a different content or instant yields a different one (element 06 RULE-1/RULE-3) |
| DoD28 | No false green | `grep -c 'verdict' services/shopping/src/main/resources/db/changelog/*checkout*` | `0` — no guard-verdict column exists; the verdict is computed, never stored (D27, element 15's changeset) |
| DoD29 | Integration | restart the service, then `GET` the checkout | `state`, the delivery choice, the recipient, the order body and `paidTotal` survive (element 15's columns) |
| DoD30 | Integration | save a recipient, order, start a new checkout as the same customer | the recipient is prefilled from `last_recipient` (D14, element 15 T8) |
| DoD31 | No false green | offer read forced to fail, then `GET` | the line is `stale`, the handover price is kept, a difference is still answered (element 08 RULE-3), the confirm refuses `OFFER_DETAILS_MISSING` |
| DoD32 | No false green | fulfilment down, then confirm, then retry | first attempt `503 FULFILMENT_UNAVAILABLE` with the frozen order stored; the retry re-sends the byte-identical body and succeeds, `200 duplicate` if it was in fact accepted |
| DoD33 | No false green | CRM down, then `GET` and confirm | checkout answers from its own stored recipient; nothing blocks (D11, D14) |
| DoD34 | No false green | two confirms in parallel | exactly one order exists; the loser answers `409` or replays the same one (element 15 `version`) |
| DoD35 | Gate | `cd services/shopping && ./gradlew build` | exit `0`, `jacocoTestCoverageVerification` at **80 % INSTRUCTION** (`services/shopping/build.gradle`), ArchUnit green — the six rule factories of `docs/arch/microservice-java-spring/arch-unit.md` and the slice rules of `code-structure.md:92-94` |
| DoD36 | Gate | `sqt check` in `services/shopping` | exit `0`, no `error`-severity violation |
| DoD37 | Gate | ArchUnit slice rules | the basket slice references no checkout type and the reverse; the only shared types are in `kernel` (D23's archive port included) |
| DoD38 | Contract | step 6 and step 12 (delivery options) | each option carries `price`, plus `listPrice` where configured: the one-box row is `price 0` with `listPrice 10490` (D32) |
| DoD39 | Failure | step 7 and step 13 (refusal bodies) | `missing[]` names the blank components beside the single code (D37) |
| DoD40 | Failure | fulfilment answers a definite `4xx` (`422 ORDER_INCOMPLETE`, `409 ORDER_HASH_CONFLICT`) | the checkout returns to `open`, `order_body`/`order_hash`/`placed_at` are cleared and `paid_total` is `null`; the customer edits and re-confirms (D38, element 15 T9) |
| DoD41 | Failure | fulfilment is unreachable or answers `5xx` | the checkout stays `confirmed`, the page offers the retry with `checkoutId` as the support reference, and the retry re-sends the byte-identical order (D34, D38) |
| DoD42 | Contract | two checkouts, one where a product price rises and one where it drops | the notice renders in both, with direction-appropriate copy (D33) |
| DoD43 | Contract | `WRÓĆ DO ZAMÓWIENIA` on the confirmation screen | the same checkout is re-read; no navigation, no second order (D35) |

**Facets not claimed:** no latency, throughput or availability SLO — no material carries such a number, so inventing one would make the gate a guess.

## Prove Definition of Value

No material contains a conversion, volume or latency baseline, so every row is a hypothesis with "baseline absent" stated explicitly. The first increment that touches production data replaces it with the recorded number.

| # | Dimension | Metric | Hypothesis (baseline absent → target) | Timeframe |
|---|---|---|---|---|
| DoV1 | User | share of opened checkouts that reach `ordered` | baseline absent → establish it, then +10 % relative | 60 days after release |
| DoV2 | User | share of confirms refused by the guard on the first attempt | baseline absent → establish it, then reduce by half | 60 days |
| DoV3 | Operational | share of handovers where re-pricing reports a difference (D31) | baseline absent → establish it, then no target in this increment — the number must come from data, not from this spec | 60 days |
| DoV4 | Operational | share of orders accepted by fulfilment on the first `POST` (no `422`/`409`) | baseline absent → establish it, then drive it toward 100 % by removing the causes the first measurement names | continuous |
| DoV5 | User | median time from `go to checkout` to `ordered` | baseline absent → establish it, no target in this increment | 30 days |

