# 11 — Checkout HTTP API

**Role:** the API the customer's client calls on the `Dostawa i płatność` page (element 01) and on the confirmation page (element 02). Reads are `GET`, every edit of the open checkout is `PATCH` — the basket's own verb split (basket D28) — and the one command that creates an order is `POST`, because it creates a resource that did not exist and must never create a second one. The entry into this slice is not here: the basket hands over in-process (basket 09, D32) and element 15 receives it.

**Spec artifact:** [`prototypes/checkout-api.prove.md`](prototypes/checkout-api.prove.md) — 24 steps covering the whole confirm path and every refusal a deployed service can reach without a fault switch. A golden is a whole body wherever a step owns one; the steps that assert less say so themselves — by their own `ignore:` list (1, 5, 6, 9, 14, 16, 17, 19, 21: volatile ids, timestamps, and the fields a step is not about) or by a bare status (22–23, whose `401`/`403` bodies are empty). Steps 2–4 carry the basket route's own full goldens, copied from `docs/specs/basket/prototypes/basket-api.prove.md` steps 2–4, because a bare `Status: 200` is not a weaker assertion under prove 0.1.0 — it is an assertion that the body is empty, which that route never answers. Element 11 §"What the scenario proves, and where the rest is proven" states, refusal by refusal, what it asserts and what element owns the rest. [`prototypes/prove.yaml`](prototypes/prove.yaml) sits beside it. Gate after every change: `prove validate prototypes/checkout-api.prove.md` (offline, exit 0, empty stdout) then `prove explain`. No `prove run` is part of this increment — no cluster is up, and the fixture adapters of elements 09, 13 and 14 are what a run would need first.

**Provenance:** board lane `checkout process`; `[SRT 85-91]` the guarded action ("we need to have all that matching"); the auth matrix and its `denyAll` default are `AppConfiguration.java:29-88`; the error envelope (`error` / `reasons` / `errors[]`) is `BasketErrorAdvice.java:57,236-257`; the duplicate answer's shape is fulfilment's own (`processing/OrderIntakeController.java:39-47`, fulfillment element 11 D-11-2). The refusal vocabulary is element 10's and element 09's — this element spells it, and invents none of it.

## Route table

| # | Method + path | Authority | Why this verb and this path |
|---|---|---|---|
| 1 | `GET /checkouts/{basketId}` | `SCOPE_customer` | a read that renders every block of element 01 in one answer — the basket's D10 pull, not a read per block |
| 2 | `PATCH /checkouts/{basketId}/delivery` | `SCOPE_customer` | element 03's `ChooseDelivery` *replaces* the one choice (D21), and `PATCH` is the basket's only update verb (D28) |
| 3 | `PATCH /checkouts/{basketId}/recipient` | `SCOPE_customer` | element 03's `SaveRecipient`: recipient and invoicing are one block on the page and are replaced whole (D14, D12) |
| 4 | `POST /checkouts/{basketId}/confirmation` | `SCOPE_customer` | element 03's `Confirm()` — the guarded action creates the order, a resource that did not exist; its idempotency is stated in the answer (`201` first, `200` + `duplicate: true` on a repeat), as fulfilment states it (`OrderIntakeController.java:28-33`) |

**`basketId` is the key, and `checkoutId` never addresses anything.** The checkout is keyed by its basket — one checkout per basket, ever (basket D32, HAND-4, element 03 RULE-1) — so the only identity a client ever calls by is the one it already had. `checkoutId` is answered by checkout's own routes because element 02's `Numer zamówienia` renders it (§1), and it is never a path parameter and never part of the basket's answer (`kernel/CheckoutHandover.java:6-10`, D41).

**Every route demands `SCOPE_customer`, with no exception.** The matrix's last statement is `denyAll` (`AppConfiguration.java:52`), so a checkout route added without a `hasAuthority(Scopes.CUSTOMER)` line answers `403` to everybody rather than leaking: the four matchers are appended to `customersOfTheBasket` (`AppConfiguration.java:63-74`) beside the six basket ones. Two answers hold for all four routes and are not repeated below:

| Status | When | Body |
|---|---|---|
| `401` | no token, or one the realm did not sign | empty, `WWW-Authenticate: Bearer` (`AppConfiguration.java:75-82`) |
| `403` | valid token without `SCOPE_customer` — the realm's `shopping-service-client` token is the one that proves it (D13, basket 07 §Auth) | empty (`AppConfiguration.java:84-87`) |

**Ownership (basket 07 §Ownership, D68).** `SCOPE_customer` says *a* customer, never *this* customer: every route compares the checkout's `customerId` with the token's subject and answers `404 CHECKOUT_NOT_FOUND` when it does not match — never `403`, which would confirm that the basket exists.

**Money on the wire** is the basket's own shape — `{ "amount": <long>, "currency": "PLN", "kind": "charge" | "discount" }`, `amount` in units of 10^-(decimals+1) (basket D34: `99,89 zł` is `99890`, so `162,92 zł` is `162920`) — so one client renders both pages with one money renderer. The one exception is a `difference`, where element 08's `direction` carries the sign and the amount is a plain `{ "amount", "currency" }`: an amount never goes negative (`Money.java:48-52`).

## 1. `GET /checkouts/{basketId}` — the open checkout

```json
{
  "basketId": "B-9c41",
  "checkoutId": "CO-7e21b9a4",
  "state": "open",
  "revision": 5,
  "currency": "PLN",
  "lines": [
    {
      "offerId": "OF-1001", "productNumber": "75423", "name": "LEGO Star Wars X-Wing", "seller": "UGREEN_POLSKA",
      "quantity": 1,
      "handoverPrice": { "amount": 99890, "currency": "PLN", "kind": "charge" },
      "currentPrice": { "amount": 99890, "currency": "PLN", "kind": "charge" },
      "discount": { "amount": 0, "currency": "PLN", "kind": "discount" },
      "lineTotal": { "amount": 99890, "currency": "PLN", "kind": "charge" },
      "state": "repriced"
    },
    {
      "offerId": "OF-1002", "productNumber": "75375", "name": "LEGO Sokół Millennium", "seller": "UGREEN_POLSKA",
      "quantity": 1,
      "handoverPrice": { "amount": 64990, "currency": "PLN", "kind": "charge" },
      "currentPrice": { "amount": 64990, "currency": "PLN", "kind": "charge" },
      "discount": { "amount": 0, "currency": "PLN", "kind": "discount" },
      "lineTotal": { "amount": 64990, "currency": "PLN", "kind": "charge" },
      "state": "repriced"
    }
  ],
  "repricedTotals": {
    "productValue": { "amount": 164880, "currency": "PLN", "kind": "charge" },
    "discountValue": { "amount": 0, "currency": "PLN", "kind": "discount" },
    "delivery": { "amount": 9990, "currency": "PLN", "kind": "charge" },
    "totalWithDelivery": { "amount": 174870, "currency": "PLN", "kind": "charge" }
  },
  "paidTotal": null,
  "order": null,
  "difference": {
    "productValue": { "direction": "same", "amount": { "amount": 0, "currency": "PLN" } },
    "delivery": { "direction": "same", "amount": { "amount": 0, "currency": "PLN" } },
    "totalWithDelivery": { "direction": "same", "amount": { "amount": 0, "currency": "PLN" } }
  },
  "deliveryOptions": [
    {
      "methodCode": "ALLEGRO_ONE_BOX", "name": "Allegro Delivery", "kind": "point",
      "price": { "amount": 0, "currency": "PLN", "kind": "charge" },
      "listPrice": { "amount": 10490, "currency": "PLN", "kind": "charge" },
      "promise": "dostawa jutro – kup do 17:50",
      "feasible": true, "reason": null
    },
    {
      "methodCode": "COURIER", "name": "Kurier", "kind": "address",
      "price": { "amount": 14990, "currency": "PLN", "kind": "charge" },
      "listPrice": null,
      "promise": "dostawa 1–2 dni robocze",
      "feasible": true, "reason": null
    }
  ],
  "delivery": null,
  "recipient": null,
  "guard": { "ready": false, "reasons": ["DELIVERY_NOT_CHOSEN", "RECIPIENT_MISSING"], "missing": ["recipient"] }
}
```

| Field | Content | Provenance |
|---|---|---|
| `basketId`, `state`, `revision` | the key, `open` \| `confirmed` \| `ordered`, the accepted handover's revision | element 03 RULE-1/RULE-13, D25 |
| `checkoutId` | `CO-` + 8 hex, minted once for the handover and **stable across revisions** | element 03 RULE-1, D25 |
| `lines[]` | element 08's `RepricedLine`, plus `productNumber` and `name` from element 14's offer read — fulfilment's `OrderLine` needs both and the handover carries neither (`services/fulfillment/src/main/java/shop/fulfillment/kernel/OrderLine.java:12`, `kernel/Handover.java:82-105`) | element 08 §Output, element 14 |
| `lines[].state` | `repriced` \| `stale` \| `unavailable` — element 08's own vocabulary; the client greys, it never re-decides | element 08 |
| `repricedTotals` | element 08's four amounts, **never** the handover's: the chosen method's price replaces `delivery` (D16) and `discountValue` passes through unchanged (D5) | element 08, D16, basket D31 |
| `paidTotal` | the amount actually charged — **`null` while `open`** (nothing is charged yet), and from `confirmed` on the amount the payment confirmation returned, **stored at the freeze as `paid_total`** (element 15 §Change list) so a read after a restart answers it without recomputing anything, equal by construction to `repricedTotals.totalWithDelivery` at the freeze: same currency, fine units, exact, no tolerance (D28, element 07 RULE-3) | element 07, D28, element 15, element 02 |
| `order` | object, **nullable** — `null` while `open` (nothing is frozen) and present **exactly** when `state` is `confirmed` or `ordered`, **explicitly `null` and never an absent key** (the same convention `delivery`/`recipient` follow); the frozen order reference element 02's card renders, never recomputed on the read | element 03 RULE-13, element 15 §Change list, element 02 VIEW-20 |
| `order.orderHash`, `order.placedAt` | the composed order's identity (`sha256:` + hex) and the instant it was minted, both non-null whenever `order` is present; minted once at the freeze and stored as `order_hash` / `placed_at` (element 15), so a retry re-sends and re-answers the same pair | element 06 RULE-3, element 12 §Idempotency, D38 |
| `order.fulfilment.processingId`, `order.fulfilment.state` | fulfilment's own reference (`OP-` + …) and its first state (`pending`), carried verbatim and never re-mapped — and `fulfilment` itself is **always nested, never absent**: while `confirmed` the block answers `{ "processingId": null, "state": null, "duplicate": false }`, which is why element 07's diff carries `order: { orderHash, placedAt }` with no receipt yet (element 07 §State diff) and this read widens it with the still-empty block. **Both members nullable** — `null` while `confirmed`, because the order is frozen but fulfilment has not accepted it yet (D38's unknown-outcome path) — filled from `ordered` on, read from `processing_id` / `fulfilment_state` (element 15), never by calling fulfilment again | fulfilment RULE-4, element 12 §Answers, element 07 §State diff, element 15 |
| `order.fulfilment.duplicate` | boolean, never null — `false` on this read, because a read creates and therefore replays nothing; `true` only in §4's `200` replay answer, and the duplicate notice element 02 VIEW-24 shows is that answer's flag, not a stored fact (element 15 stores no such column) | element 12 RULE-2, element 02 VIEW-24 |
| `difference` | element 08's record against the handover, one `direction` each — this is what element 01's notice (VIEW-11) renders and the guard does **not** refuse on (element 10 §Not conditions) | element 08, basket D31 |
| `deliveryOptions[]` | element 04's enabled entries in configured order, each with its two configured amounts — `price` (charged) and `listPrice` (**nullable**: the struck amount, `null` when the entry carries no strike, D32) — and element 09's verdict flattened to `feasible` + `reason` (element 09's code, `null` when feasible); the client greys an infeasible row and states its reason, and re-derives nothing (basket 07 §Read shape) | D3, D10, element 04 RULE-2, element 09 |
| `delivery`, `recipient` | `delivery` is `null` until chosen; `recipient` is `null` until the checkout holds one **or a prefill exists** — element 05 RULE-8 resolves the customer's last-used recipient (then the CRM) on the read and never stores it (D55). Both are **explicitly null**, never absent — an absent key never means "not chosen" (fulfillment 11 §Snapshot null policy). Populated, `delivery` is element 03's frozen choice — `methodCode`, `price`, `location {kind, pointId or address}` — and `recipient` is exactly §3's body: `name`, `phone`, `address {street, postalCode, city, country}`, `invoice {needed, buyerName, nip}`, the same four address components and the same paths `missing[]` names (D37, D40) — **with one exception: a block that is a prefill carries §3's shape and `null` components.** Element 05 RULE-1's prefill is a last-used recipient or a CRM profile, and a CRM profile states only some components, so the one it omitted answers `null` (`"phone": null`, `"address": null`) while §3 keeps **requiring** every component on the write: the write route's rule is unchanged and a client round-trips a prefill into `PATCH …/recipient` by filling the absent parts — `null` here is "the source did not state it", never "keep the stored value" (D55, D56) | D21, D14, D12, D37 |
| `guard` | element 10's verdict, flattened: `ready`, its ordered `reasons[]` and the `missing[]` naming the absent components as payload paths (`recipient`, `recipient.phone`, `invoice.nip`), empty when no component-level condition refused (element 10 C3/C4, D37); **never stored** — while `open` it is computed from C1–C5 on every read, and on `confirmed`/`ordered` the read answers `ready: true` with `reasons: []` and `missing: []` because an order exists, re-consulting nothing (element 10's precondition: the guard is consulted only in `open`) (D27) | element 10, D27, D37 |

**This element's wire example is its own checkout, and its order is its own.** `B-9c41` / `CO-7e21b9a4` / `4d0a7e…` / `OP-2026-0002` is one checkout with one order in every golden here and in every `prove` step. D19 #15/#16 fixed `CO-3f7a91c4` / `OP-2026-0001` as the docset's invented example identity, and element 03's instance B illustrates another content on it (two of each line, `COURIER`, total `344750`, order `9f2c…` at `10:00:00Z`); reusing the id here would show one checkout carrying two orders (element 06 RULE-3, element 03 RULE-12), so this element departs from the shared value and says so. Element 02's screen renders the `paidTotal` field this answer defines, for a checkout of its own (`B-5d09` / `CO-8b2e4f10` / `OP-2026-0003`, D31), and `prototypes/README.md:126` names `CO-3f7a91c4` as D19's example for elements 03, 06 and 07 — so no reader takes those ids for this element's.

**The golden adds up.** `repricedTotals.productValue` is the sum of the two `lineTotal`s (`99890 + 64990 = 164880`), and `totalWithDelivery` is that plus the handover's `delivery` (`164880 + 9990 = 174870`) — before a method is chosen nothing is replaced (element 08 RP-9). `prototypes/checkout-api.prove.md` step 6 is this same body.

**The goldens assume element 04's two configured entries as it states them** — `ALLEGRO_ONE_BOX` (`point`) charged `0` with a `listPrice` of `10490` (`04-delivery-method.md:48-58`, the capture's `smartPrice`) and `COURIER` (`address`) at `14990` with `listPrice: null` (`:66-76`). Choosing the point method therefore *lowers* the delivery from the handover's `9990` to `0`: `repricedTotals.totalWithDelivery` becomes `164880` and the difference is `cheaper 9990` on `delivery` and on the total (element 08 RP-2, D16). A deployment whose configured price differs answers other amounts; the shape of the answer is what this element fixes.

**Two amounts per option, and only one of them is money the customer pays.** `price` is charged and is the only one that reaches `repricedTotals.delivery`, `difference.delivery` and the confirmation's `amount`; `listPrice` is the amount the page strikes out beside it and is **nullable** — `null` on every entry that carries no strike, which is `COURIER` and both fixture-only rows (**D32**, element 04 RULE-2). The pair is read from the catalogue as configured, so `10490 → 0` on the one-box row is a strike of a configured amount and never a computed discount: the page's `oszczędzasz` is `listPrice − price` (element 01 VIEW-10). The field is on the read only; the choice route (§2) carries `methodCode` and `location` and never an amount (element 03 RULE-8).

**On `confirmed` and `ordered` the same body answers read-only.** `state` names the frozen state, and `deliveryOptions[]` is still the configured list, rendered read-only from the frozen delivery choice while both `PATCH` routes answer `422 CHECKOUT_NOT_OPEN` — the page renders the delivery, it cannot be chosen. The guard's verdict is **not** among the frozen facts: nothing stores it, and the read does not re-consult C1–C5 either — element 10 is consulted only in state `open` (`10-checkout-guard.md:62-66`) — so it answers `guard: { "ready": true, "reasons": [], "missing": [] }` **because an order exists**: the guard is what let the content be frozen, and a `reasons[]` entry names only what still blocks an order that does not exist yet (D27, element 10). `order` is the one block this read adds in those states: `null` in `open` and present exactly from `confirmed` on, so the card element 02 renders — `processingId · stan state` (VIEW-20) and `Numer zamówienia` — comes from this single answer, and a re-read after a restart answers the same `orderHash` and `placedAt` from the stored columns (D35, element 15). `checkout-api.prove.md` asserts that body in steps 18 and 21.

**`checkoutId` is answered here, and the basket's own API still carries none of it.** D41 keeps the id out of the *basket's* HTTP answer (`kernel/CheckoutHandover.java:6-10`: "the receiving slice answers it, the basket returns it to its own caller and never publishes it on the wire"), not out of checkout's. Element 02's `Numer zamówienia` renders `CO-` + 8 hex and this element is the wire it renders from, so checkout's own `SCOPE_customer` routes answer the id, ownership-checked like every other field (basket 07 §Ownership); element 03 RULE-1's "never appearing on the wire" is read the same way, as the basket's wire.

| Status | When | Body |
|---|---|---|
| `200` | the basket has a checkout and it is this customer's | above |
| `404` | no handover was ever accepted for that basket, or it belongs to another customer | `{ "error": "CHECKOUT_NOT_FOUND", "basketId": "B-9c41" }` |

## 2. `PATCH /checkouts/{basketId}/delivery` — choose the one delivery (element 03 `ChooseDelivery`, D21)

```json
{ "methodCode": "ALLEGRO_ONE_BOX", "location": { "kind": "PICKUP_POINT", "pointId": "POINT-WRO-001" } }
```

| Field | Type | Rule | Provenance |
|---|---|---|---|
| `methodCode` | string, required | one `methodCode` of `deliveryOptions[]`; element 04's `code`, under the name element 09 and element 10 use | element 04 RULE-1 |
| `location.kind` | `PICKUP_POINT` \| `ADDRESS`, required | fulfilment's two names (`services/fulfillment/src/main/java/shop/fulfillment/kernel/DeliveryLocation.java:13`), never a third: `point`/`address` is element 04's configuration vocabulary and `place` element 09's, and they all name these two | element 04 RULE-3, element 06 RULE-7 |
| `location.pointId` | string, required for a `point` method | the opaque point id; an `address` method carries none and takes the stored recipient's address, which is why it cannot be chosen before the recipient exists (element 04 RULE-3) | element 04 RULE-4, D14 |

**Two `kind` vocabularies, on purpose, and one of them is not echoed.** `deliveryOptions[].kind` is `point` \| `address` — element 04's configuration vocabulary, which is how a client greys a row; the request's `location.kind` is fulfilment's `PICKUP_POINT` \| `ADDRESS`. A client must not copy the option's `kind` into the request: the option's `kind` decides whether a point or an address is needed, and the request then names that choice in fulfilment's two words (element 06 RULE-7, `DeliveryLocation.java:13`).

`200` answers the **whole view of section 1**, re-priced: the client re-renders from one payload instead of merging its own optimistic state (basket 07 §Read shape).

| Status | When | Body |
|---|---|---|
| `422` | the method is not one of the configured, enabled entries — element 09's `METHOD_UNKNOWN`; a switched-off code is that same refusal, never a second one (element 09 M1) | `{ "error": "DELIVERY_METHOD_UNKNOWN", "methodCode": "INPOST_LOCKER" }` |
| `422` | the location does not match the method — none, or the other kind (element 09's `LOCATION_REQUIRED`) | `{ "error": "DELIVERY_LOCATION_MISSING", "methodCode": "ALLEGRO_ONE_BOX" }` |
| `422` | element 09 excludes a configured method for this content (`CONTENT_NOT_ELIGIBLE`) | `{ "error": "DELIVERY_METHOD_NOT_FEASIBLE", "methodCode": "ALLEGRO_ONE_BOX", "reason": "CONTENT_NOT_ELIGIBLE" }` |
| `422` | the checkout is not `open` — `confirmed` (frozen, the order exists) or `ordered` | `{ "error": "CHECKOUT_NOT_OPEN" }` |
| `409` | the write lost an optimistic lock (basket D62 — retryable) | `{ "error": "CONCURRENT_MODIFICATION" }` |
| `400` | an undeclared component or a body that does not read as this command — a missing `pointId` on a point method is **not** this row, it is `422 DELIVERY_LOCATION_MISSING` above | `{ "errors": [ { "field": "methodCode", "message": "…" } ] }` |
| `404` | as in section 1 | `{ "error": "CHECKOUT_NOT_FOUND", "basketId": "…" }` |

The `reason` is element 09's own code (I1–I12 list them against its iterations); the error code is the wire's, one per refusal the client must be able to tell apart. `DELIVERY_METHOD_NOT_FEASIBLE` is the confirm's guard reason (element 10 C2) as well as this route's refusal, deliberately: element 03 also clears an infeasible choice after a newer handover (D24), and one name keeps the two paths recognisable. `INPOST_LOCKER` above is the one place this element names a code the configuration does not carry: the configured list is exactly `ALLEGRO_ONE_BOX` and `COURIER` (element 04), so an unknown-code refusal is the one answer no configured code can prove.

## 3. `PATCH /checkouts/{basketId}/recipient` — recipient and invoicing (element 03 `SaveRecipient`, D14, D12)

```json
{
  "name": "Celina Klient",
  "phone": "+48504773082",
  "address": { "street": "Żwirki i Wigury 7/9", "city": "Wrocław", "postalCode": "54-621", "country": "PL" },
  "invoice": { "needed": true, "buyerName": "Bottega sp. z o.o.", "nip": "8992740123" }
}
```

| Field | Type | Rule | Provenance |
|---|---|---|---|
| `name` | string, required | the consignee — `Odbiorca przesyłki` (`docs/raw/materials/checkout.json` `checkout.recipient.name`) | element 05 |
| `phone` | string, required | as transcribed (`checkout.recipient.phone`); no format check — no material fixes one, and a refused phone loses the sale | element 05, element 10 C3 |
| `address` | object, required | `street`, `city`, `postalCode`, `country` — the four components element 05 splits the three display lines into and fulfilment requires (`.../Address.java:8`) | element 05, D14 |
| `invoice.needed` | boolean, required | the page's checkbox (`checkout.recipient.invoice.checked`); element 05's `invoice` flag, element 10's `invoicing.needed` — one fact, three names, this one on the wire | element 05, element 10, D12 |
| `invoice.buyerName`, `invoice.nip` | string, required when `needed` is `true` | captured and carried verbatim — no NIP checksum, no VAT, no invoice document (D12) | D12, element 06 RULE-9 |

`200` answers the whole view of section 1 with `recipient` populated, and writes the contact block to the CRM through element 13's port. The stored recipient is the checkout's own (D14): the CRM write failing never fails this route.

| Status | When | Body |
|---|---|---|
| `422` | `invoice.needed: true` and `buyerName` or `nip` absent — element 10's C4, refused at the write for a field the customer can fix on this very page | `{ "error": "INVOICING_DATA_INCOMPLETE", "reasons": ["INVOICING_NIP_MISSING"], "missing": ["invoice.nip"] }` |
| `422` | the checkout is not `open` — `confirmed` (frozen, the order exists) or `ordered` | `{ "error": "CHECKOUT_NOT_OPEN" }` |
| `409` | optimistic-lock loss | `{ "error": "CONCURRENT_MODIFICATION" }` |
| `400` | a missing, blank or undeclared component | `{ "errors": [ { "field": "phone", "message": "…" } ] }` |
| `404` | as in section 1 | `{ "error": "CHECKOUT_NOT_FOUND", "basketId": "…" }` |

`reasons[]` here names the absent component as `INVOICING_BUYER_NAME_MISSING` or `INVOICING_NIP_MISSING` — the marker kept unchanged, so that `index.md`'s DoD18 row still holds — and **`missing[]` is added beside it here**, naming the same component as a payload path of this very request: `invoice.nip` above, `invoice.buyerName` when it is the one missing (**D37**). That array is the one element 10's C4 verdict carries and the shape fulfilment answers `422 ORDER_INCOMPLETE` with, one string per absent component, so a client reads `missing[]` on both the write path and the confirm path. The marker stays because the write route is not a guard refusal and a cited code is not retired in a review pass: the error names the condition, `missing[]` names the field.

## 4. `POST /checkouts/{basketId}/confirmation` — element 03 `Confirm()`, the guarded action (`[SRT 85-91]`)

```json
{ "revision": 5 }
```

`revision` is the one the page was rendered from (section 1). It is what makes "all that matching" true: a newer handover re-prices the same checkout (D25) and the customer must not order content the page never showed (element 03 RULE-5). It is the same field and the same refusal the in-process intake already uses (`ShoppingException.Error.HANDOVER_STALE`, `ShoppingException.java:56`, `CheckoutService.java:53-57`) — not a second concept.

**Evaluation order**, one transaction. A **first attempt** (state `open`) runs every step; a **retry** (state `confirmed`) runs
steps 6–7 only, because steps 3–5 already passed and their outcome is frozen. The freeze point is **after step 5 succeeds**: the
checkout becomes `confirmed` — its content, `orderHash` and `placedAt` frozen — only once the payment confirmation has
succeeded, so `503 PAYMENT_UNAVAILABLE`, `422 PAYMENT_DECLINED` or `422 PAYMENT_AMOUNT_MISMATCH` at step 5 leaves it `open` with
everything the customer entered (element 03 RULE-13):

1. ownership and state — `open` runs the whole list, `confirmed` jumps to step 6, `ordered` answers the stored result (§4 table,
   `200` + `duplicate: true`);
2. `revision` against the revision held — older is `409 HANDOVER_STALE`;
3. re-pricing through element 14 and element 08 — a `totalWithDelivery` other than the one the last read answered is `422
   PRICE_CHANGED` (element 03 RULE-5). The baseline is the **quoted** total, not the handover's: a customer who chose a
   method of another price and confirmed it is confirming the number the page showed (element 08 RP-2, D16);
4. the guard (element 10) over the state — `422 CHECKOUT_NOT_READY` with its ordered `reasons[]` **and** the `missing[]` naming
   the absent components (`recipient`, `recipient.phone`, `invoice.nip` — D37), `OFFER_DETAILS_MISSING` among the reasons when
   element 14's read left a line without `productNumber`/`name` (element 10 C5, element 08 RULE-3/RULE-4);
5. the payment confirmation (element 07, D15/D22) with the re-priced total — `503 PAYMENT_UNAVAILABLE` when the port does not
   answer, `422 PAYMENT_DECLINED` when it answers that the payment did not happen (element 07 RULE-6, Q-07-3), `422
   PAYMENT_AMOUNT_MISMATCH` when it confirms another amount than `repricedTotals.totalWithDelivery` (D22). The guard
   never inspects it: element 10 has no payment field, so a confirmation could not satisfy a guard condition on the read path;
6. composition (element 06) and `POST /orders` (element 12) — a retry re-sends the order stored at step 6 of the first attempt,
   `orderHash` and `placedAt` included, and composes nothing new; a **definite `4xx`** from fulfilment releases the checkout to
   `open` and discards that order, so the next attempt composes again (element 03 RULE-13, D38);
7. `ordered` is recorded and the basket is archived through `kernel`'s `BasketArchive` port, which the basket slice implements
   with `ArchivedBasket(basketId, checkoutId, orderedAt)` (D23, element 15 §Change list).

**Why `confirmed` is a retry and not a `409`.** `confirmed` is reached in two ways, and only one of them is another caller: a
fulfilment refusal or an outage leaves the checkout `confirmed` with its order frozen (element 03 RULE-13, element 12 §Answers),
and the customer's next confirm is the retry that claim depends on. So the state cannot be the concurrency gate — `@Version` is,
exactly as it is on every other write of this service (basket D62): the first attempt that commits the transition from `confirmed`
to `ordered` wins, a second attempt in flight answers `409 CONCURRENT_MODIFICATION`, and an attempt that arrives afterwards finds
`ordered` and answers the replay. A retry therefore never re-decides anything: it re-sends the frozen order, fulfilment answers
`200 duplicate` when the first call did land and `201` when it did not, and both add up to exactly one order. The state set is
closed — `open → confirmed → ordered`, no fourth state (D25) — with one back-edge, `confirmed → open`, which only a **definite**
fulfilment refusal performs (element 03 RULE-13, D38); a newer handover therefore only ever re-prices an `open` checkout and never
touches a frozen order.

`PRICE_CHANGED` is **not** a guard condition — element 10 lists the difference among the things it never refuses — and the guard's `reasons[]` therefore never contains it. It is the confirm's own refusal: nobody confirms a number they never saw.

| Status | When | Body |
|---|---|---|
| `201` | first confirmation, order accepted by fulfilment | below |
| `200` | the checkout is already `ordered` — the replay | the same body with `order.fulfilment.duplicate: true`, the same `orderHash` and the same `processingId`, **never a second order**; answered from the stored order reference, never by calling fulfilment again (§Idempotency) |
| `409` | `revision` is older than the one held | `{ "error": "HANDOVER_STALE", "revision": 1, "heldRevision": 5 }` |
| `409` | a concurrent attempt held the `CheckoutProcess` row (`@Version`, basket D62 — retryable) | `{ "error": "CONCURRENT_MODIFICATION" }` |
| `400` | the body carries no `revision`, or a component the command does not declare | `{ "errors": [ { "field": "revision", "message": "…" } ] }` |
| `422` | the total moved after the page was rendered | `{ "error": "PRICE_CHANGED", "difference": { "productValue": { "direction": "dearer", "amount": { "amount": 2000, "currency": "PLN" } }, "delivery": { "direction": "same", "amount": { "amount": 0, "currency": "PLN" } }, "totalWithDelivery": { "direction": "dearer", "amount": { "amount": 2000, "currency": "PLN" } } } }` — element 14's `catalog: price-changed` fault moves `OF-1001` from `99890` to `101890` |
| `422` | element 10 refused | `{ "error": "CHECKOUT_NOT_READY", "reasons": ["DELIVERY_NOT_CHOSEN", "RECIPIENT_MISSING"], "missing": ["recipient"] }` |
| `422` | the confirmation states another amount than the re-priced total (D22) | `{ "error": "PAYMENT_AMOUNT_MISMATCH", "confirmed": { "amount": 166880, "currency": "PLN", "kind": "charge" }, "total": { "amount": 164880, "currency": "PLN", "kind": "charge" } }` |
| `422` | the payment service answered that the payment did not happen (element 07 RULE-6, Q-07-3) | `{ "error": "PAYMENT_DECLINED" }` |
| `503` | the payment confirmation could not be obtained | `{ "error": "PAYMENT_UNAVAILABLE" }` |
| `502` | fulfilment refused the composed order — `422 ORDER_INCOMPLETE`, `409 ORDER_HASH_CONFLICT`, or any other `4xx` (`code: REQUEST_REJECTED`) | `{ "error": "FULFILMENT_REFUSED", "code": "ORDER_INCOMPLETE", "missing": ["lines.name"] }` |
| `503` | fulfilment did not answer, or refused our credentials | `{ "error": "FULFILMENT_UNAVAILABLE" }` |
| `404` | as in section 1 | `{ "error": "CHECKOUT_NOT_FOUND", "basketId": "…" }` |

The success body:

```json
{
  "basketId": "B-9c41",
  "checkoutId": "CO-7e21b9a4",
  "state": "ordered",
  "order": {
    "orderHash": "sha256:4d0a7e…",
    "placedAt": "2026-11-26T10:14:07Z",
    "fulfilment": { "processingId": "OP-2026-0002", "state": "pending", "duplicate": false }
  }
}
```

`order.fulfilment` is nested exactly where element 03 §Instance B puts it (`order: { orderHash, placedAt, fulfilment: { processingId, state, duplicate } }`), so the wire and the process document are one shape; `state` is fulfilment's own first state, carried verbatim and never re-mapped (fulfilment RULE-4). `orderHash` is element 06's identity of the content and `placedAt` when the guard passed. The read of §1 answers this same `order` block from the same stored columns for a checkout in `confirmed` or `ordered` — `null` while `open` — with `duplicate: false`, because only this replay answer carries `true`; that is what element 02's screen renders from one `GET` (D35).

**Nothing is lost by a refusal.** A refusal before the order exists — `409`, `422`, `404`, `400` — leaves the checkout `open` with
the recipient and delivery stored (element 03 RULE-9), the basket untouched (basket HAND-6, D19) and no re-entry of data on the
retry. A refusal *after* the order exists is split by what fulfilment's answer proves (**D38**, element 03 RULE-13): a **definite
`4xx`** (`502 FULFILMENT_REFUSED` with `ORDER_INCOMPLETE`, `ORDER_HASH_CONFLICT` or `REQUEST_REJECTED`) returns the checkout to
`open` and discards the frozen order — everything the customer entered is kept, the page is editable again, and the next confirm
composes a new order — while a **`5xx`, a timeout or a rejected credential** (`503 FULFILMENT_UNAVAILABLE`) leaves it `confirmed`
with the order frozen and the retry is the step-6 resend described above. Both are safe for one reason: `orderHash` and `placedAt`
are minted once and stored before the first call (element 15, element 12 §Idempotency), so a resent order is the same order to
fulfilment, and a released one is re-composed under a key fulfilment has never seen.

## Guard reason codes — element 10's, spelled here

The five codes are element 10's own, in its own order (C1–C5). This element adds nothing to the set, removes nothing, and is the
one place they are written on the wire.

| # | Code | Raised when |
|---|---|---|
| 1 | `DELIVERY_NOT_CHOSEN` | `delivery` is `null` |
| 2 | `DELIVERY_METHOD_NOT_FEASIBLE` | the chosen method is not feasible for the content — element 09's `excluded`, or a choice element 03 cleared after a newer handover (D24) |
| 3 | `RECIPIENT_MISSING` | `recipient` is `null`, or a stored component is blank — **one code for absence and incompleteness** (element 10 Q10.2); which component is absent is named in `missing[]` (`recipient` for the whole block, `recipient.phone`, `recipient.address.postalCode`, …) |
| 4 | `INVOICING_DATA_INCOMPLETE` | `invoice.needed` is `true` and `buyerName` or `nip` is blank — `missing[]` names which: `invoice.buyerName`, `invoice.nip` |
| 5 | `OFFER_DETAILS_MISSING` | element 14's read failed for a line, so `productNumber`/`name` cannot reach the order |

- `reasons[]` is an array of **strings**: no row is named, unlike the basket's `BLOCKED_BY_ITEMS`, whose `reasons[]` is an array of
  objects because it greys rows (basket 07 §Error contract, D33). The two shapes never appear in one answer.
- `missing[]` sits beside `reasons[]` and names the **components** the codes C3 and C4 refuse, as payload paths of §1/§3 —
  `recipient`, `recipient.phone`, `recipient.address.postalCode`, `invoice.buyerName`, `invoice.nip` — one string per absent
  component, in the request's own field order, and the whole-block form (`recipient`) when the block itself is absent
  (**D37**). It mirrors fulfilment's `422 ORDER_INCOMPLETE missing[]` one for one ("one string per failed order part, named as a
  payload path", `docs/specs/fulfillment/11-fulfillment-http-api.md:84`), it is **always present** — `[]` when only C1, C2 or C5
  refused, because those name no component — and its format is a default rather than a contract, as fulfilment's is. The code
  names the condition, the array names the field: the guard answers no `*_MISSING` marker at all, and §3's write refusal keeps
  its single `INVOICING_NIP_MISSING` marker beside the same `missing[]`.
- The order is the contract: the same state serialises the same list in the same order on every call (element 10 G13–G15).
- `OFFER_DETAILS_MISSING` is a refusal, never a `5xx` — on both paths: the **read** answers `200` with the line `stale` and the
  handover price kept (element 08 B-2/B-4, element 14 §Failure), and the **confirm** refuses here. There is no
  `OFFER_READ_UNAVAILABLE` on this API at all; element 08's `blocked` flag is the same fact on the re-pricing side and feeds this
  condition.

**There is no `NOTHING_*` code on this API.** An empty selection is refused by the basket as `422 NOTHING_SELECTED` before a
handover exists (basket 07 §Error contract, HAND-1), and element 10 keeps no condition for content absence at all (C1 is the
delivery). A `NOTHING_*` branch here would be a code no client can provoke.

## Error advice — one owner, thirteen new constants

`ShoppingException` today holds basket vocabularies plus `HANDOVER_STALE` (`services/shopping/src/main/java/shop/shopping/kernel/ShoppingException.java:39-57`),
and `BasketErrorAdvice` maps **ten** of them — two `404`s, six `422`s, one `409` and one `503`, and nothing else
(`BasketErrorAdvice.java:74-81`), rethrowing everything else into a framework `500` (`:158-163`). Every code this element answers
therefore needs **both** a constant and an advice row — except two: the guard's, because element 10 rule 5 forbids an `Error` for
a refusal, so `CHECKOUT_NOT_READY` is rendered from the verdict by the confirm handler and is deliberately **not** a constant;
and `CHECKOUT_FROZEN`, which **is** a new constant but carries no row here, because no route of this API carries a handover
(D29) — the basket answers it at its own command (element 15 §Change list). This element is where both are fixed:

| Code | `ShoppingException.Error` | Status | Advice row |
|---|---|---|---|
| `HANDOVER_STALE` | exists (`ShoppingException.java:56`) | unmapped today — a `500` | `409` |
| `CONCURRENT_MODIFICATION` | exists (`:55`) | mapped (`BasketErrorAdvice.java:78`) | `409`, unchanged |
| `CHECKOUT_NOT_FOUND` | **new** | — | `404`, naming `basketId` |
| `CHECKOUT_NOT_OPEN` | **new** | — | `422` |
| `CHECKOUT_NOT_READY` | **none** — element 10 rule 5: a guard refusal raises no `Error` | — | `422` with `reasons[]` and `missing[]`, rendered from the verdict by the confirm handler |
| `DELIVERY_METHOD_UNKNOWN` | **new**, carrying `methodCode` | — | `422` |
| `DELIVERY_LOCATION_MISSING` | **new**, carrying `methodCode` | — | `422` |
| `DELIVERY_METHOD_NOT_FEASIBLE` | **new**, carrying `methodCode` and element 09's reason | — | `422` |
| `INVOICING_DATA_INCOMPLETE` | **new**, carrying the absent component | — | `422` with `missing[]` |
| `PRICE_CHANGED` | **new**, carrying element 08's `difference` | — | `422` |
| `PAYMENT_UNAVAILABLE` | **new** | — | `503` |
| `PAYMENT_AMOUNT_MISMATCH` | **new**, carrying `confirmed` and `total` | — | `422` |
| `PAYMENT_DECLINED` | **new** | — | `422` |
| `FULFILMENT_REFUSED` | **new**, carrying fulfilment's `code` and `missing[]` | — | `502` |
| `FULFILMENT_UNAVAILABLE` | **new** | — | `503` |
| `CHECKOUT_FROZEN` | **new**, added beside `HANDOVER_STALE` by element 15 (`15-handover-intake.md` §Change list) | — | **none in this element**, because no route of this API carries a handover — checkout invents no status for it. Its only wire form is the basket refusing the basket's own command: `422 CHECKOUT_FROZEN` on `PATCH /baskets/{basketId}/checkout`, the reading of D29's "no HTTP code of its own" the operator settled for this increment (element 15 §Change list) |

**Thirteen** new constants and **thirteen** new advice rows: the twelve wire codes above each need both, `CHECKOUT_FROZEN` is
the thirteenth constant and has no row here, and `HANDOVER_STALE`'s `409` is the thirteenth row — the only one for a code that
already exists. `CHECKOUT_NOT_READY` is the one answer outside both counts and outside the switch: element 10 rule 5 says a
guard refusal raises no `ShoppingException.Error`, so the confirm renders the verdict as a `422` with `reasons[]` and `missing[]` in the same
envelope — a refusal is answered, never raised. **The envelope widens with the codes, and this element fixes that too**: the
service's one `Refusal` record carries `error`, `basketId`, `offerId` and the `BLOCKED_BY_ITEMS` rows today
(`BasketErrorAdvice.java:236-237`), while the rows above name `methodCode`, `reason`, `revision`/`heldRevision`, `difference`,
`confirmed`/`total` and fulfilment's `code` + `missing[]`. `refused()` therefore builds the body per code — one record per
shape, all four statuses from the same `@ExceptionHandler` — and `INVOICING_DATA_INCOMPLETE`'s and `CHECKOUT_NOT_READY`'s `missing[]` is an
array of **strings**, which is precisely why it cannot reuse `Refusal.reasons`, the array of objects `BLOCKED_BY_ITEMS` needs and the
shape §Guard reason codes says never appears beside it. The advice itself stays **one** class for the service — the basket's
`@RestControllerAdvice` gains the rows rather than a second advice appearing beside it (two advices on one exception type is an
ambiguity Spring resolves by order, which is a bug waiting for a refactor).

## What the scenario proves, and where the rest is proven

| Refusal | Status | Proven by |
|---|---|---|
| `422 CHECKOUT_NOT_READY` (guard, three of five codes) | `11` | `checkout-api.prove.md` step 7 — `DELIVERY_NOT_CHOSEN`, `RECIPIENT_MISSING`, and step 13's invoicing refusal covers `INVOICING_DATA_INCOMPLETE` |
| `409 HANDOVER_STALE` | `11` | step 8 |
| `400` (`revision` absent) | `11` | step 9 |
| `422 DELIVERY_METHOD_UNKNOWN` | `11` | step 10 |
| `422 DELIVERY_LOCATION_MISSING` | `11` | step 11 |
| `422 INVOICING_DATA_INCOMPLETE` | `11` | step 13 |
| `400` (recipient component blank) | `11` | step 14 |
| `422 CHECKOUT_NOT_OPEN` | `11` | step 20 |
| `404 CHECKOUT_NOT_FOUND` | `11` | step 24 |
| `401` / `403` | `11` | steps 22–23 |
| `422 DELIVERY_METHOD_NOT_FEASIBLE` | not asserted | needs a configured `excluded` verdict, i.e. a deployment whose policy excludes a method — element 09's fixture iterations **I9** and **I12** prove the `CONTENT_NOT_ELIGIBLE` verdict (I4–I8 produce `LOCATION_REQUIRED`/`METHOD_UNKNOWN`), and no end-to-end run can both exclude a method and choose it |
| `422 PRICE_CHANGED` | not asserted | needs a price move between two steps; element 08 §RP-1…RP-8 prove the comparison, and Q23 records why one run cannot |
| `422 PAYMENT_AMOUNT_MISMATCH`, `422 PAYMENT_DECLINED`, `503 PAYMENT_UNAVAILABLE` | not asserted | need a fake answering a wrong amount, a declined payment, or a payment port that is down — element 07's own iterations, reachable only through a fault switch |
| `502 FULFILMENT_REFUSED`, `503 FULFILMENT_UNAVAILABLE`, `409 CONCURRENT_MODIFICATION` | not asserted | need a fulfilment that refuses, is down, or two confirmations in flight; the mapping from each answer is element 12 §Answers and the concurrency argument is §4 above |

Three halves the scenario does assert, because they are guarantees rather than refusals: the basket is `archived` after `ordered`
(step 19, D23); a refused edit changes nothing and the view still answers the stored recipient and delivery (step 21, D14); and a
repeat answers the same `orderHash` **and** the same `processingId` (step 17), which is what "never a second order" means on the
wire.

## Idempotency

| Route | Repeated call |
|---|---|
| `GET` | pure read, no effect |
| `PATCH …/delivery`, `PATCH …/recipient` | absolute replacement of the named block; the same body twice leaves the same state |
| `POST …/confirmation` | **`200` + `duplicate: true`, the same `orderHash` and the same `processingId`** — never a second order. A checkout already `ordered` answers from the stored order reference and calls fulfilment **never**; a checkout `confirmed` (a `502`/`503` left it there) is the only case that calls again, re-sending the stored order byte-identically (element 12 §Idempotency) |

## Open questions

`Q13` is `log.md`'s own row and stays there. The questions this element and its four siblings open (`Q18`–`Q25`) are recorded in
the elements that own them: `log.md` is the operator's register and runs to `D40`/`Q15`, its rows citing these elements' questions
by their local ids (`Q-07-1`, `Q-10.2`, `Q-19`, `Q-21`, `Q-25`), and a row is added there by the operator, never by an element.

| ID | Question | Recommendation |
|---|---|---|
| Q13 (`log.md`, open) | how does shopping obtain `SCOPE_shopping-service` for `POST /orders`? The realm carries the scope and the `shopping-service-client` (`services/shopping/src/test/resources/shopping-realm.json:39-46,70-84`), but that client has `directAccessGrantsEnabled: true` and `serviceAccountsEnabled: false`, so the token today comes from a password grant by the `service` user (`run-apps/SKILL.md:44`) — a caller cannot do that on its own behalf | **client-credentials against the existing `shopping-service-client`**: flip `serviceAccountsEnabled` to `true` on that one client and let the adapter mint and cache its own token until expiry. One flag on a client that already exists, one service identity for both hops, no new client, secret or user. Until the flag is flipped the adapter cannot obtain the scope, so the confirm cannot work on a real deployment — that is the blocker, not the port shape (element 12 §Obtaining the scope) |
| Q23 (new) | is `422 PRICE_CHANGED` reachable at all, given that every read re-prices and answers fresh totals? | **Yes, and it stays.** The window is the one the customer occupies: read at `t0`, confirm at `t1`, price moved in between — element 03 RULE-5 says nobody confirms a number they never saw, and `PAYMENT_AMOUNT_MISMATCH` alone would not cover it (the fake confirms the checkout total it is asked for). It cannot be proven in one `prove` run — a price moving mid-run needs the `catalog: price-changed` fault switched between two steps — so element 08's own iterations prove the comparison and this scenario proves the surrounding path. The eight questions this element and its siblings open are recorded in their own `## Open questions`, and `log.md` — the operator's register, running to D40/Q15 — carries the decisions that settle them |
| Q24 (new) | one flag under three names across the slice: `invoice` in the checkout document (element 03 §Instance B, element 05 RULE-4), `invoicing.needed` in the guard's own state (element 10 §Interface, C4), and `invoice.needed` on the wire (this element §3). Is that three spellings of one flag a defect? | **No — one name per boundary, and this element is the wire authority: `invoice: { needed, buyerName, nip }`.** The checkout stores the customer's checkbox as `invoice`, the guard judges it as `invoicing.needed`, the client sends `invoice.needed`; each boundary maps one field, and element 05 §`invoice` names all three in that order. Nesting keeps the three invoicing facts together and gives the absent state one spelling (`needed: false` with both company fields `null`). `needed` is the word to adopt if the operator ever wants one name everywhere, and the change would then be in element 03's document and element 10's state, not here |

## Recommendations

1. **Prove the replay first** — "a second confirm answers `200 duplicate` with the same `processingId`" is the difference between one order and two, and it is one step (step 17).
2. **Keep the whole view in every answer** — one payload per render, so the client never merges its own state into a re-priced checkout.
3. **Never let a refusal cost the customer the recipient** — `422`/`502`/`503` keep everything but the order (D14, basket HAND-6).
4. **Do not add a checkout route without a matcher line** — `denyAll` (`AppConfiguration.java:52`) answers `403` to everybody, which is the safe failure and still a missing feature.
