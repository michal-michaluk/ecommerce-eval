# 06 — Order

**Role:** **Definition**, immutable and versionless. Produced by `CheckoutProcess` (Process, element 03) at its terminal transition; no Editor exists in this slice — nobody designs or edits an order here, and once created it is never touched again `[SRT 98-99]`. The same content shape is fulfilment's `Definition` (fulfilment element 01): this element specifies the copy the checkout owns and hands over.

Decisions `D<n>` are this folder's [`log.md`](log.md); `basket D<n>` is `docs/specs/basket/log.md`; `fulfilment spec.md D<n>` is `docs/specs/fulfillment/spec.md`. Speech is the authoritative `.srt` (D8).

**Definition:** the frozen document handed to fulfilment — what the customer bought, where it goes, how it is paid and to whom it is invoiced. It carries **no money** (fulfilment `spec.md` D5): no price, no total, no currency, no difference. Identity is the canonical content digest, `orderHash`; it has **no states**, because it is created once and never changes `[SRT 98-108]`.

**Provenance:** board event `ordered` — the only crossing out of the `checkout process` lane into `fulfillment order processing` (`docs/raw/ecommerce-eventstorming.jpg`, `index.md` §Input materials row 1); `[SRT 98]` "order is basically immutable document", `[SRT 106]` "we basically need to fulfill it", `[SRT 107]` an adjusted order is a *different* order; outbound contract `docs/specs/fulfillment/12-order-handover.md`; shapes `services/fulfillment/src/main/java/shop/fulfillment/kernel/{Order,OrderLine,Delivery,DeliveryLocation,Payment,Invoicing,Address}.java`.

## Instance A — pickup point, consumer, one line

```yaml
orderHash: "sha256:c41f0e…"                    # elided suffix, as fulfilment element 01 elides it
placedAt: "2026-11-26T15:52:31Z"               # the instant the guarded action passed [SRT 85-91]
lines:
  - productNumber: "75423"
    name: "LEGO Star Wars SMART Play X-Wing Czerwona Piątka Luke'a 75423"
    quantity: 1
delivery:
  methodCode: ALLEGRO_ONE_BOX                    # one of element 04's two shipped codes; charged 0,00 zł
  location: { kind: PICKUP_POINT, pointId: KRA01M }
payment:
  methodCode: PAY_DEFERRED                      # only the method crosses (D22, element 07 RULE-2)
invoicing:
  buyerName: Jan Kowalski
  nip: null                                     # a consumer order carries none (D12)
  address: { street: "ul. Mineralna 5A", city: "Kraków", postalCode: "30-001", country: PL }
```

## Instance B — address delivery, two lines, company invoicing

```yaml
orderHash: "sha256:8db530…"
placedAt: "2026-11-26T16:10:52Z"
lines:
  - productNumber: "51200"
    name: "UGREEN Hub Adapter Stacja Revodok USB-C Do 3xUSB USB-C HDMI 4K 30Hz PD 100W"
    quantity: 1
  - productNumber: "75423"
    name: "LEGO Star Wars SMART Play X-Wing Czerwona Piątka Luke'a 75423"
    quantity: 3
delivery:
  methodCode: COURIER
  location: { kind: ADDRESS, address: { street: "ul. Mineralna 5", city: "Kraków", postalCode: "30-001", country: PL } }
payment:
  methodCode: BANK_TRANSFER
invoicing:
  buyerName: Firma Testowa Sp. z o.o.
  nip: "6761234567"                             # only when invoicing is wanted (D12)
  address: { street: "ul. Mineralna 5", city: "Kraków", postalCode: "30-001", country: PL }
```

`delivery.methodCode` is one of element 04's two shipped codes (`ALLEGRO_ONE_BOX`, `COURIER`); `payment.methodCode` stays illustrative, because no payment method list exists in any material and the fake confirmation supplies it (D2, D15, D22). Instance B differs in the location **kind** (`PICKUP_POINT` → `ADDRESS`), in the line set and in `invoicing.nip`; all three are inside the canonical form, so the two contents necessarily hash differently (element 12 §`orderHash`; RULE-1).

## Identity — one hash, one order

- `orderHash` is the digest of the checkout's **own** versioned canonical form `checkout-order/v1` — `placedAt`, one record per line (product number, name, quantity, ascending), `delivery` (method code, location kind, point id, the four address components), `payment` (method code), `invoicing` (buyer name, tax id, the four address components) — every component length-prefixed or `-` when absent (this element RULE-1; fulfilment keeps a form of its own and re-digests the body it receives — `processing/OrderIntakeService.java:45-52`).
- Two orders with equal content are the same order: equality is the hash, not a number (`Order.java:61-69` on the receiving side, fulfilment `spec.md` D4).
- **A different content yields a different `orderHash`** — the form covers every field above, so a different location kind, a different quantity, a different `placedAt` or a different `nip` is a different order. That is precisely how a retry is told from a second order, and how the adjusted order `[SRT 107]` becomes a document of its own.
- The two forms are **independent by design**: fulfilment treats the submitted hash as the caller's claim and decides duplicates by comparing **its own** digest of the content (`processing/OrderIntakeService.java:40-49`), so this hash only has to be stable, content-derived and unique (element 12 §Idempotency). A change to our form is `checkout-order/v2` and a new hash — never a silent edit (the `basket-handover-v3` precedent, basket D51).
- **The version string is a record inside the digest**, not a prefix outside it: our form begins with `record("form", "checkout-order/v1")`, the same technique fulfilment applies inside **its own** form with **its own** constant (`Order.java:101`) — never this one — so every component, the version included, is length-prefixed and the digest is a function of content and version only. The two forms stay independent by design: checkout digests into `checkout-order/v1`, fulfilment re-digests the received body into `shop.fulfillment.order/v1`, and a retry is safe because the frozen body is byte-identical (element 12 §Idempotency).
- **Every example carries its own hash.** The four **hashed** order instances of this docset differ in content and therefore in `orderHash` — `c41f0e…` (A), `8db530…` (B), `9f2c…` (the checkout of element 03 instance B, `placedAt 2026-11-26T10:00:00Z`) and `4d0a7e…` (the order element 11's confirm answers, `placedAt 2026-11-26T10:14:07Z`); the suffixes are elided, and the distinctness is the assertion RULE-1 makes — the last two differ in their lines, in their delivery method and in their `placedAt`, three components of the form, so no pair of these four is one document. A fifth order exists and shows no hash: element 02's screen renders `CO-8b2e4f10` with `OP-2026-0003` on its own checkout `B-5d09` (D31). Each example also has its **own checkout**, so none of the five carries two orders (RULE-3): element 11's is `B-9c41` / `CO-7e21b9a4` with `OP-2026-0002`, element 03's instance B is `B-7f3a` / `CO-3f7a91c4` with `OP-2026-0001` (its instance A is the same checkout before any order exists, D25), element 02's is `B-5d09` / `CO-8b2e4f10` with `OP-2026-0003`, and A and B are each a checkout of their own — their `placedAt` `15:52:31Z` and `16:10:52Z` differ from each other and from both named ones, and a different `placedAt` is a different order (RULE-1), so neither is a retry of another instance.

## Behaviour

- **Created** only by `CheckoutProcess.Confirm()` when the guard and the payment confirmation passed (element 03 RULE-9, `[SRT 85-91]`); the composition is a pure function of the checkout's accepted content (table below).
- **Read** by the outbound handover, which posts it as `{orderHash, placedAt, lines, delivery, payment, invoicing}` to `POST /orders` with `SCOPE_shopping-service` (`processing/OrderHandover.java:21-27`, D13).
- **Never changed.** No operation edits it, no operation re-posts it with other content. An `Order` in hand is already the answer: a repeat of `Confirm` re-sends the same value and fulfilment answers `200 duplicate` (D13, fulfilment element 12 RULE-2).
- **Not cancelled here.** A change negotiated with the customer happens outside the system `[SRT 100-105]` and arrives as a different order `[SRT 107]`.

## Domain rules

- **RULE-1 Identity is content.** `orderHash` is the `sha256:` digest of the versioned form `checkout-order/v1` over `placedAt`, the lines, `delivery`, `payment` and `invoicing` (this element's own form; fulfilment keeps a form of its own and digests the received body again — `processing/OrderIntakeService.java:45-49`). The encoding discipline is the one fulfilment applies inside its form (`Order.java:91-121`); the constant is ours. No server-assigned number, no checkout id and no basket id participates; lines are hashed in ascending product-number order whatever order the checkout listed them in, and the hash is minted once with `placedAt` and stored, not recomputed (element 12 §Idempotency).
- **RULE-2 No states, no mutation.** The order is created once and never changes; it has no lifecycle and no status — every state in the fulfilment lane belongs to its `OrderProcessing` (fulfilment element 02), not to the order `[SRT 98-99]`. An adjustment is a different order with a different hash `[SRT 107]`.
- **RULE-3 One order per checkout.** A checkout produces at most one order, and a repeated `Confirm` returns the same one (element 03 RULE-12). Nothing in the checkout mints a second order for the same accepted content.
- **RULE-4 Content is complete or refused.** Lines (≥ 1), `delivery` with its one location, a non-blank `payment.methodCode`, a non-blank `invoicing.buyerName` and a complete address must all be present; anything absent is fulfilment's `422 ORDER_INCOMPLETE` with one `missing[]` entry per failed part (`Order.java:44-52`, `OrderLine.java:14-24`, `Delivery.java:10-16`, `Payment.java:12-15`, `Invoicing.java:13-22`, `Address.java:10-15`). The guard (element 10) refuses locally first, so a `422` is a defect and not a customer answer.
- **RULE-5 No money.** Prices, discounts, totals, currency, the delivery price and the reported difference never appear in the order (fulfilment `spec.md` D5; `Payment.java:8-9` states the absence for payment). The checkout keeps them; this document does not carry them and fulfilment does not read them.
- **RULE-6 Line identity and order.** One line per product number, `quantity ≥ 1`, `productNumber` and `name` non-blank; the constructor sorts ascending by product number and refuses a duplicate with `ORDER_LINE_DUPLICATE` (`Order.java:53-54`, `Order.java:139-148`, `FulfillmentException.java:22`, `OrderLine.java:14-24`).
- **RULE-7 One location, consistent with its kind.** `PICKUP_POINT` carries `pointId` and no address; `ADDRESS` carries an address and no `pointId` (`DeliveryLocation.java:16-21`, fulfilment element 01 RULE-7).
- **RULE-8 Method codes are opaque.** `delivery.methodCode` comes from the chosen delivery (element 04) and `payment.methodCode` from the payment confirmation (element 07); both are copied verbatim and neither is enumerated or validated here (fulfilment element 01 RULE-5, `Payment.java:6`).
- **RULE-9 `nip` only when invoicing is wanted.** A consumer order carries `nip: null`, which is the one optional component; a blank `nip` is refused (`Invoicing.java:9`, `Invoicing.java:17-19`, D12). No checksum, no VAT, no invoice document (D12).
- **RULE-10 The address is complete in all four components.** `street`, `city`, `postalCode` and `country` are each non-blank, in the delivery address when the location is `ADDRESS` and in the invoicing address always (`Address.java:10-21`, `Invoicing.java:20-22`).
- **RULE-11 `placedAt` is taken once.** It is the instant the guarded action passed `[SRT 85-91]` — element 12 dates the same instant as the moment "we have new order in the system" `[SRT 95]` — it is the first component of our canonical form, and it is persisted with the hash before the call (element 12 §Idempotency, `Order.java:102` on the receiving side); a retry must reuse it — re-taking the clock would change the form under a stored hash and turn a safe retry into a `409`.
- **RULE-12 No seller.** The handover's `seller` groups the basket's shipments and never crosses: seller name, address and NIP are our configuration, not order content (fulfilment element 01 RULE-6, `Handover.java:82-89`).

## Field mapping — accepted checkout content → order

| Order component (wire name) | Source in the checkout | Transformation | Provenance |
|---|---|---|---|
| `orderHash` | composed | `sha256:` over checkout's own canonical form, version `checkout-order/v1`; minted with `placedAt`, stored, never recomputed | RULE-1, `Order.java:91-121` (the encoding discipline, inside fulfilment's own form) |
| `placedAt` | the instant the guarded action passed (element 03) | ISO-8601 instant, reused unchanged on retry | `[SRT 85-91]`, `Order.java:102`, RULE-11 |
| `lines[].productNumber` | element 14's `OfferSnapshot.productNumber`, matched to the handover row by `offerId` | ascending product number, one row per number; absent from the read ⇒ the confirm refuses `OFFER_DETAILS_MISSING` | `14-offer-price-read.md:31`, `14-offer-price-read.md:57`, `OrderLine.java:15-18`; the handover itself carries no product number (`Handover.java:82-89`) |
| `lines[].name` | element 14's `OfferSnapshot.name` (the catalogue title) | as read, non-blank; absent ⇒ `OFFER_DETAILS_MISSING` | `14-offer-price-read.md:32`, `14-offer-price-read.md:58`, `OrderLine.java:19-21` |
| `lines[].quantity` | `selection[].quantity` of the handover | integer as it crossed; the checkout never re-quantifies | `OrderLine.java:22-24` |
| `delivery.methodCode` | the chosen delivery method (element 04) | verbatim, opaque | `Delivery.java:11-13`, RULE-8 |
| `delivery.location.kind` | the choice's location kind | `PICKUP_POINT` or `ADDRESS` | `DeliveryLocation.java:16-21` |
| `delivery.location.pointId` | the pick-up point of the choice, when kind is `PICKUP_POINT` | verbatim | `DeliveryLocation.java:16-21` |
| `delivery.location.address.{street,city,postalCode,country}` | `recipient.address` of the checkout, copied only when kind is `ADDRESS` | four components, each non-blank — one address serves delivery and invoicing | element 05 RULE-6, `Address.java:10-21` |
| `payment.methodCode` | `PaymentConfirmation.method` (element 07) | verbatim, opaque — the confirmation's `id` and `amount` stay behind | D22, `Payment.java:12-15` |
| `invoicing.buyerName` | `recipient.buyerName` when `invoice: true`, **`recipient.name` when `false`** | non-blank either way — a consumer order has no company name and still needs a buyer name | element 05 RULE-4, `Invoicing.java:14-16` |
| `invoicing.nip` | `recipient.nip` when `invoice: true`, else `null` | `null` is legal, blank is not | element 05 RULE-4, `Invoicing.java:17-19` |
| `invoicing.address.{street,city,postalCode,country}` | `recipient.address` — the same one address, always | four components, each non-blank | element 05 RULE-6, `Invoicing.java:20-22`, `Address.java:10-21` |

Deliberately **not mapped**, and why — nothing the checkout holds is left unaccounted for:

- **Process identity, not document content:** `checkoutId`, `basketId`, `revision`, `contentDigest`, `customerId` (basket D41 keeps `checkoutId` off the wire; `customerId` is who is billed, and the order bills `invoicing`).
- **Money (RULE-5, fulfilment `spec.md` D5):** `currency`, `currentPrice`, `discount`, `lineTotal`, `handoverTotals.*`, `repricedTotals.*`, `difference.*`, `delivery.price`.
- **Process state (RULE-2):** `state`, `receivedAt`, `repricedAt`, `basketArchived` — a document created once has no state to carry.
- **Facts the order does not need:** `selection[].seller` (RULE-12); `selection[].availability` — it decided that a row could cross and is re-read by element 14 for the order's identity, so a shipped copy would be a second truth about orderability; `deliveryEstimates` (they are *when*, not *what*, and fulfilment's first customer-facing state comes from its own processing).
- **Recipient fields fulfilment has no place for:** `recipient.phone`, `recipient.invoice` (the flag decides `buyerName`/`nip`, element 05 RULE-4; `Delivery`, `DeliveryLocation` and `Invoicing` carry no receiver phone and no flag).
- **The confirmation beyond its method:** `paymentConfirmation.id` and `paymentConfirmation.amount` (RULE-5, element 07 RULE-2).

So `CheckoutProcess` is fully partitioned: the table above is what the order keeps, and every remaining field is either money (RULE-5) or process state (RULE-2).

## State diff

Not applicable — the order has no states. The diff that matters is A → B above: a different location kind, a different line set and a different `nip`, therefore a different canonical form and a different `orderHash`.

## Domain events

`Order` emits none of its own. The event announcing its existence is `ordered` — the board's own word, on the boundary bar out of the `checkout process` lane (`docs/raw/ecommerce-eventstorming.jpg`): `{ checkoutId: CO-3f7a91c4, orderHash: "sha256:9f2c…", processingId: OP-2026-0001, state: pending }` (element 03 §Domain events).

## Failure outcomes

| Failure | Order outcome |
|---|---|
| a line with a blank product number or name | refused before the call (RULE-6); had it crossed: `422 ORDER_INCOMPLETE` with `lines.name` / `lines.productNumber` |
| two lines for one product number | refused before the call; fulfilment answers `ORDER_LINE_DUPLICATE` naming the product (`FulfillmentException.java:22`) |
| `quantity` 0 or negative | refused before the call; fulfilment answers `422 ORDER_INCOMPLETE` with `lines.quantity` |
| `delivery` without a location, or both point and address | `422 ORDER_INCOMPLETE` with `delivery.location.pointId` / `delivery.location.address` (`DeliveryLocation.java:24-28`) |
| blank `payment.methodCode` | refused before composition — the port must never answer one (element 07 RULE-1, §The port). Payment is **not** a guard condition: element 10 declares C1–C5 and no payment condition at all, and the confirmation is **step 5 of the confirm sequence** (element 11 §4), whose refusals are `503 PAYMENT_UNAVAILABLE`, `422 PAYMENT_DECLINED` and `422 PAYMENT_AMOUNT_MISMATCH` — none of them about a missing method. Had a blank crossed, fulfilment answers `422 ORDER_INCOMPLETE` with `payment.methodCode` (`Payment.java:13-15`) |
| an address component blank | `422 ORDER_INCOMPLETE` with `address.<component>` (`Address.java:17-21`) |
| a consumer order without a `nip` | allowed — `nip: null` is the named absent state (RULE-9, `Invoicing.java:9,17-19`). This is `invoice: false` only: a **wanted** invoice without a tax id never reaches this element, because element 10's C4 refuses `INVOICING_DATA_INCOMPLETE` and element 11 answers `422 INVOICING_DATA_INCOMPLETE` first (element 05 RULE-5) |
| a used `orderHash` carrying other content | `409 ORDER_HASH_CONFLICT` — a defect in the canonical form, never a retryable answer (`processing/OrderIntakeService.java:45-49`) |
| the same order sent again | `200 duplicate` with the same `processingId`, no second order (D13, fulfilment element 12 RULE-2) |

## Open questions

| ID | Question | Recommendation |
|---|---|---|
| Q-06-1 (**settled**) | the two canonical forms: checkout owns `checkout-order/v1` (§Identity, RULE-1) and fulfilment re-digests the received body into `shop.fulfillment.order/v1` (`Order.java:100-112`) — how does a submitted hash relate to the one fulfilment computes? | **Closed, as §Identity states it**: the forms are **independent by design**; fulfilment treats the submitted hash as the caller's claim and decides duplicates on its own digest, so a retry is safe because the frozen body is byte-identical (`docs/specs/checkout/12-order-handover.md` §Idempotency: "a retry therefore resends a byte-identical body"). Checkout computes no fulfilment form, and our version string is a `record("form", …)` inside **our** digest, so a `v1 → v2` bump changes every one of our hashes |
