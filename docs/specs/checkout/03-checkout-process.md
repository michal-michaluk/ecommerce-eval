# 03 — CheckoutProcess

**Role:** **Process** — it owns the lifecycle that spans the delivery choice, the recipient, the payment confirmation, the guard and the order, and it owns the transitions between them (D20). One mutable, stateful instance per basket; its terminal transition is what creates the `Order` (element 06) and archives the basket (D23).

**Why Process and not Editor.** An Editor is a surface somebody *designs* in, and the living-configuration flavour of it states that the current state is authoritative with no freeze step (basket 02 §Role). Nobody designs a checkout and nothing here is configuration: the customer only fills in what the guard demands `[SRT 82]`, and the last step is a freeze — the content becomes an immutable `Order` at one instant `[SRT 98]`. An editable surface that never freezes is the opposite of what `[SRT 85-91]` describes.

**Why not Definition.** A Definition never mutates; a change is a new version. A `CheckoutProcess` mutates on every newer handover (D25, basket D31), on `ChooseDelivery`, on `SaveRecipient` and on `Confirm`. The Definition of this story is the `Order` (element 06), produced *by* this Process and never edited afterwards `[SRT 98-108]`.

**Why not Execution.** No append-only event record is specified for the checkout: the board's lane carries three events in total and the narration names no history of a checkout `[SRT 76-108]`. The only durable facts are the current state and the order it produced.

Decisions `D<n>` are this folder's [`log.md`](log.md); `basket D<n>` is `docs/specs/basket/log.md`; `fulfilment spec.md D<n>` is `docs/specs/fulfillment/spec.md`. Speech is the authoritative `.srt` (D8).

**Definition:** the accepted basket handover plus everything the customer decided about it up to the moment fulfilment accepted the order. Identity `checkoutId` (`CO-<8hex>`, minted by the slice — `CheckoutService.java:69-71`), **keyed by `basketId`**: one checkout per basket ever (basket D32, HAND-4), re-priced in place by every newer revision (D25).

**Provenance:** board lane `checkout process` (`docs/raw/ecommerce-eventstorming.jpg`, item 1 of `index.md` §Input materials): commands `choose delery method` [sic], `choose payment method`; read models `checkout`, `delivery method options`, `previous invoicing data`; policies `delivery methods policy`, `payment methods policy`; events `delivery setuped` [sic], `invoicing data picked`, `payment method picked`; actor `customer`; the boundary bars `basket-management → checkout-process` and `checkout-process → fulfilment`. Behaviour from `docs/raw/ecommerce-eventstorming.improved.srt` segments 76–108 (D8), cited as `[SRT n]`.

## Instance A — `open`, freshly received, before any choice

```yaml
checkoutId: CO-3f7a91c4            # minted by the slice, never on the wire (basket D41)
basketId: B-7f3a                   # the key: one checkout per basket (basket D32)
handoverId: B-7f3a                 # == basketId (basket D32)
revision: 7                        # the revision this checkout holds (basket D35)
contentDigest: "sha256:5c1e…"      # basket-handover-v3, rows plus totals (basket D41, basket D51)
customerId: C-42
currency: PLN
state: open
receivedAt: "2026-11-26T09:40:03Z"
lines:                             # as the basket composed them, a snapshot and never a claim (HAND-5)
  - { offerId: OF-1001, seller: UGREEN_POLSKA, quantity: 1, availability: { status: available, reason: stillOnSale, stale: false },
      currentPrice: { amount: 99890, currency: PLN }, discount: { amount: 0, currency: PLN, kind: discount },
      lineTotal: { amount: 99890, currency: PLN } }
handoverTotals:                    # the basket's totals, replaced by the re-priced ones (D16, basket D31)
  productValue: { amount: 99890, currency: PLN }
  discountValue: { amount: 0, currency: PLN, kind: discount }
  delivery: { amount: 9990, currency: PLN }
  totalWithDelivery: { amount: 109880, currency: PLN }
deliveryEstimates:                 # element 07 RULE-8: one computed answer per seller shipment, never a range
  - { seller: UGREEN_POLSKA, etaDate: "2026-12-03", dispatchDay: "2026-12-02", transitDays: 1, calendar: "PL-2026w48",
      reason: null, blockedItems: [] }
delivery: null                     # ChooseDelivery has not happened (D21: exactly one, later)
recipient: null                    # SaveRecipient has not happened (D14)
paymentConfirmation: null          # Confirm has not happened (D15, D22)
repricedTotals: null
difference: null
order: null
```

## Instance B — `ordered`: delivery, recipient, payment confirmation, re-priced totals, the order

```yaml
checkoutId: CO-3f7a91c4
basketId: B-7f3a
handoverId: B-7f3a
revision: 9                        # a newer handover re-priced the same checkout (D25, basket D31)
contentDigest: "sha256:8b40…"
customerId: C-42
currency: PLN
state: ordered                     # open → confirmed → ordered (D25)
receivedAt: "2026-11-26T09:40:03Z"
repricedAt: "2026-11-26T09:52:10Z"
lines:                             # re-priced: two rows, quantities 2 and 2
  - { offerId: OF-1001, seller: UGREEN_POLSKA, quantity: 2, availability: { status: available, reason: stillOnSale, stale: false },
      currentPrice: { amount: 99890, currency: PLN }, discount: { amount: 0, currency: PLN, kind: discount },
      lineTotal: { amount: 199780, currency: PLN } }
  - { offerId: OF-1002, seller: UGREEN_POLSKA, quantity: 2, availability: { status: available, reason: stillOnSale, stale: false },
      currentPrice: { amount: 64990, currency: PLN }, discount: { amount: 0, currency: PLN, kind: discount },
      lineTotal: { amount: 129980, currency: PLN } }
handoverTotals:
  productValue: { amount: 329760, currency: PLN }
  discountValue: { amount: 0, currency: PLN, kind: discount }
  delivery: { amount: 9990, currency: PLN }
  totalWithDelivery: { amount: 339750, currency: PLN }
deliveryEstimates:                 # element 07 RULE-8: one computed answer per seller shipment, never a range
  - { seller: UGREEN_POLSKA, etaDate: "2026-12-03", dispatchDay: "2026-12-02", transitDays: 1, calendar: "PL-2026w48",
      reason: null, blockedItems: [] }
delivery:                          # D21: one method with one location for the whole content
  methodCode: COURIER
  price: { amount: 14990, currency: PLN }       # 14,99 zł, element 04's configured Courier price; replaces handoverTotals.delivery (D16)
  location: { kind: ADDRESS, address: { street: "ul. Mineralna 5", city: "Kraków", postalCode: "30-001", country: PL } }
recipient:                         # kept across the re-price (D24), reused on the next visit (D14)
  name: Jan Kowalski
  phone: "+48512345678"
  address: { street: "ul. Mineralna 5", city: "Kraków", postalCode: "30-001", country: PL }
  invoice: false                            # element 05's flag, `invoice.needed` on the wire (D12)
  buyerName: null                           # element 05 RULE-4: both invoice fields are absent while the flag is off
  nip: null
paymentConfirmation:               # element 07, three fields only (D22): id, method, amount
  id: PAY-9f21c7
  method: PAY_DEFERRED
  amount: { amount: 344750, currency: PLN }     # = 329760 productValue + 14990 delivery = 344750, i.e. repricedTotals.totalWithDelivery (element 07 RULE-3)
repricedTotals:                    # the checkout's own numbers, never the handover's (basket D31, HAND-5)
  productValue: { amount: 329760, currency: PLN }   # 199780 (99890 × 2) + 129980 (64990 × 2) = 329760
  discountValue: { amount: 0, currency: PLN, kind: discount }
  delivery: { amount: 14990, currency: PLN }
  totalWithDelivery: { amount: 344750, currency: PLN }   # 329760 + 14990 = 344750
difference:                        # element 08's record against the handover (basket D31, D16); `direction` because an amount never goes negative (Money.java:48-52)
  productValue: { direction: same, amount: { amount: 0, currency: PLN } }
  delivery: { direction: dearer, amount: { amount: 5000, currency: PLN } }        # 14990 − 9990 = 5000
  totalWithDelivery: { direction: dearer, amount: { amount: 5000, currency: PLN } }   # 344750 − 339750 = 5000, equal to the delivery delta because the rows did not move
order:                             # element 06, the only thing that crosses
  orderHash: "sha256:9f2c…"                         # this content only — X-Wing×2 + Sokół×2, COURIER, PAY_DEFERRED (element 06 RULE-1, form `checkout-order/v1`)
  placedAt: "2026-11-26T10:00:00Z"
  fulfilment: { processingId: OP-2026-0001, state: pending, duplicate: false }   # 201 from POST /orders (D13); OP-YYYY-NNNN (OrderProcessingId.java:14)
basketArchived: true               # the terminal transition archived the basket (D23)
```

## Behaviour

| Operation | Precondition | Effect | Event |
|---|---|---|---|
| `Receive(Handover)` | no checkout for `basketId`, or the digest differs from the held one | mints `checkoutId`, stores the lines, the handover totals and the estimate in state `open` (`CheckoutService.java:63-66`) | `checkoutOpened` |
| `Reprice(Handover)` | checkout `open` and `revision` newer than the held one (Q-03-1) | lines, handover totals, estimate and `revision` replaced; `repricedTotals` and `difference` recomputed by element 08; **recipient kept**, delivery re-validated and cleared when the new content makes it infeasible (D24) | none on the board `[SRT 76-108]`; the `CheckoutProcess` records the new revision |
| `ChooseDelivery(methodCode, location)` | state `open`; the method is offered by element 04 and feasible for this content by element 09 | the one delivery of the checkout is stored with its price, which replaces `handoverTotals.delivery` (D16, D21) | `deliverySetUp` |
| `SaveRecipient(name, phone, address, invoice, buyerName, nip)` | state `open` | recipient stored with the checkout and reused on the next visit (D14); `buyerName` and `nip` are stored only while `invoice: true`, and dropped when it is off (D12, element 05 RULE-4) | `recipientSaved` |
| `Confirm()` | state `open`; the guard passes (element 10, `[SRT 86-91]`); **then** the payment confirmation answers the checkout total (element 07); the order is complete (element 06) | `open → confirmed` — content frozen at `placedAt`, the freeze point being **after** the confirmation succeeds (element 11 §4 steps 4 → 5), then `POST /orders` with `SCOPE_shopping-service`; `201` or `200` → `confirmed → ordered`; a **definite `4xx`** refusal → `confirmed → open` with the frozen order discarded (RULE-13, D38); the basket is archived through the kernel port (D23) | `ordered` |
| `Confirm()` on `confirmed` | state `confirmed` — the order is frozen, fulfilment has not accepted it | steps 6–7 are replayed with the stored order: `orderHash` and `placedAt` are re-sent unchanged (element 11 §4 evaluates `confirmed` as steps 6–7 only), so fulfilment answers `200 duplicate` when the first call landed and `201` when it did not — one order either way (RULE-12); a definite `4xx` on this attempt releases the checkout to `open` as well (RULE-13, D38) | `ordered` when fulfilment accepts |
| `Confirm()` again on `ordered` | state `ordered` | no-op answering the same order: the content is unchanged, so the `orderHash` is unchanged (RULE-12) | — |

## Domain rules

- **RULE-1 Identity.** A checkout is identified by `checkoutId` = `CO-` + eight hex characters, minted by this slice (`CheckoutService.java:69-71`), and **keyed by `basketId`**: one checkout per basket, ever (basket D32, HAND-4). The id is **stable across revisions** — a newer handover replaces the digest and the revision, never the id (D25) — answered to the basket as the receipt (`kernel/CheckoutHandover.java:16`) and never appearing on the wire (basket D41).
- **RULE-2 Handover-only entry.** No checkout exists without a `Handover`: there is no create route and no empty checkout, and the state `open` can only be reached from a payload the basket already filtered (HAND-1, HAND-2, `[SRT 85-86]`). The slice's only entry today is `CheckoutHandovers.accept` (`CheckoutService.java:52-66`).
- **RULE-3 A stale handover is refused.** `revision` older than the one held for that `basketId` is refused with `HANDOVER_STALE` (`ShoppingException.java:56`), and nothing is stored (basket D35, `CheckoutService.java:53-57`). That code answers one case and no other: a frozen checkout answers `CHECKOUT_FROZEN` (RULE-13).
- **RULE-4 A digest replay is the same checkout.** The same `contentDigest` (basket D41) answers the same `checkoutId` and leaves the state untouched (`CheckoutService.java:58-60`); the same revision carrying a **different** digest is accepted as new content rather than swallowed (`CheckoutService.java:58-60`).
- **RULE-5 Handover prices are not trusted.** Lines, the four totals and the estimate cross as the basket computed them, and they are a **snapshot**: the checkout re-prices (element 08) and reports the difference (basket D31, HAND-5). `repricedTotals` — never `handoverTotals` — is what the guard, the payment confirmation and the customer see, and the `difference` element 08 reports is `{ productValue, delivery, totalWithDelivery }`, each with a `direction` and a non-negative amount, because an amount never goes negative (`Money.java:48-52`). A total that moved after the page was rendered is refused so nobody confirms a number they never saw (element 11 step 3, `422 PRICE_CHANGED`).
- **RULE-6 One currency.** Every amount in the checkout is in `currency`, taken from the handover; there is no conversion anywhere (basket D21; `Money.java:18` states it, `Money.java:161` refuses a foreign amount with `CURRENCY_MISMATCH` rather than converting).
- **RULE-7 Recipient kept, delivery re-validated.** A newer handover keeps the recipient and re-validates the delivery choice against the new content, clearing it when it became infeasible (D24). No other field survives a re-price: lines, totals, estimate and difference are recomputed.
- **RULE-8 One delivery per checkout.** Exactly one method with one location covers the whole handover content — not one per seller shipment (D21). A checkout therefore holds at most one `delivery`, and `Confirm` is impossible without it.
- **RULE-9 Nothing crosses before the guard.** The order is composed and sent only when the re-pricing, the guard (element 10) and then the payment confirmation (D15) all pass, in that order — otherwise the state stays where it was `[SRT 85-91]`, "it is important that we validate everything". The company's obligation to deliver starts at that passing action `[SRT 90]`.
- **RULE-10 `ordered` is irreversible.** From `ordered` there is no transition, no edit and no cancellation: the order is an immutable document `[SRT 98-99]`, "we basically need to fulfill it" `[SRT 106]`; a change negotiated with the customer happens outside the system and produces a different order `[SRT 100-107]`.
- **RULE-11 `ordered` archives the basket.** The success transition closes the customer's basket through a `kernel` contract port implemented by the basket slice (D23) — never a slice-to-slice dependency, because only `kernel` may be shared and there it must be public (`docs/arch/microservice-java-spring/code-structure.md:77-98`, `code-structure.md:88-90`); the port is named as a business noun and public because another slice implements it (`code-structure.md:115`). The state it writes is the basket's own `archived` — already named as "the terminal state a completed checkout leaves behind" in the slice's enum (`BasketState.java:4-6`) — but that enum is package-private, so the port carries its own `kernel` type, **`ArchivedBasket(basketId, checkoutId, orderedAt)`**: the basket the order closed, the checkout that closed it and when, all three already held here, and the basket needs nothing else to write its own state (Q-03-5). One operation, `archive(ArchivedBasket)`, on `kernel`'s `BasketArchive`, answering whether it had already been archived so a retry is a no-op. **A refusal never archives the basket; `ordered` archives it** (D23).
- **RULE-12 At most one order per checkout.** The `orderHash` is the digest of the checkout's own versioned canonical form `checkout-order/v1` and `placedAt` is not re-taken on a retry (element 06 RULE-1). Fulfilment digests the submitted body again into its own form for its own duplicate detection, so the two forms are independent and a retry is safe for one reason only: the frozen body is byte-identical, so both digests are unchanged. A `Confirm` on `confirmed` therefore replays steps 6–7 and answers `200 duplicate` once the first call landed, and a `Confirm` on `ordered` answers the same order — no second order exists (D13, fulfilment element 12 RULE-2).
- **RULE-13 The state set is closed, the freeze point is the payment confirmation, and a definite refusal releases it.**
  `open`, `confirmed`, `ordered`, and no fourth: no material and no code supports another one (D25). The paths are
  `open → confirmed → ordered` plus **one back-edge, `confirmed → open`**, which only a **definite** fulfilment refusal performs
  (**D38**) — never a handover and never a customer action. A handover that arrives while the checkout is `confirmed` or `ordered` is therefore refused with the kernel error **`CHECKOUT_FROZEN`** — the typed refusal beside `HANDOVER_STALE` (RULE-3), carried by the in-process port, which is the only path a handover has, and with **no HTTP code of its own** because no route carries a handover (element 15 §Change list adds the constant). `confirmed` means the order is **frozen and the call to fulfilment may be retried** — not that a call is in flight: the content is frozen at the end of step 5, and the order is composed at step 6 with its `orderHash` and `placedAt` — `placedAt` being the instant the guarded action passed (element 06 RULE-11) — and stored before `POST /orders` in the same transaction, so a committed `confirmed` always carries it and every later `Confirm` replays steps 6–7 with it (element 11 §4, element 12 §Idempotency). Concurrency is therefore not the state but the row's optimistic lock: a `Confirm` running while another holds the checkout answers `409 CONCURRENT_MODIFICATION` and writes nothing (`@Version`, basket D62, element 11 §4). A refusal **before the payment confirmation succeeds** — `409 HANDOVER_STALE` (step 2), `422 PRICE_CHANGED` (step 3), `422 CHECKOUT_NOT_READY` from the guard (step 4), `503 PAYMENT_UNAVAILABLE`, `422 PAYMENT_DECLINED` or `422 PAYMENT_AMOUNT_MISMATCH` (step 5) — leaves it `open`, because nothing was frozen: the freeze point is after the confirmation, not after the guard (element 11 §4 steps 4 → 5). A refusal **after** it is split by what fulfilment's answer proves (**D38**, element 12 §Answers): a **definite `4xx`** — `502 FULFILMENT_REFUSED` with `ORDER_INCOMPLETE`, `ORDER_HASH_CONFLICT` or `REQUEST_REJECTED` — means nothing was accepted, so the checkout **returns to `open`**, the frozen order is discarded (`orderHash`, `placedAt` and `fulfilment`, so nothing is re-sent) and the customer repairs the data. On the row element 15 §Change list creates that release is a **write**: `order_body`, `order_hash` and `placed_at` are cleared with it and `paid_total` returns to `null`, because the read answers `paidTotal: null` exactly while the checkout is `open` (element 11 §1) — a released checkout must never show a paid amount it no longer holds; a `5xx`, a timeout or a rejected credential — `503 FULFILMENT_UNAVAILABLE` — means the outcome is **unknown**, so it **stays `confirmed`** and **only an identical retry is allowed**, re-sending the same frozen content. The release keeps what the customer entered — recipient, delivery and the payment confirmation (D14, D24) — and asks the payment port again on the next attempt, with the same `checkoutId` as its idempotency reference (element 07 §Port, D36), so a released checkout is never a second charge.

## State diff — `open` → `ordered`

The middle transition (`open` → `confirmed`) is depicted in element 07 §State diff, because the confirmation is what
produces it (element 11 §4 step 5); this element owns the transition, that one shows the instance.

```diff
  checkoutId: CO-3f7a91c4
  state: open
+ state: ordered
- revision: 7
+ revision: 9
- contentDigest: "sha256:5c1e…"
+ contentDigest: "sha256:8b40…"
+ repricedAt: "2026-11-26T09:52:10Z"
  lines:
-   - { offerId: OF-1001, quantity: 1 }
+   - { offerId: OF-1001, quantity: 2 }
+   - { offerId: OF-1002, quantity: 2 }
- delivery: null
+ delivery: { methodCode: COURIER, price: { amount: 14990, currency: PLN },
+             location: { kind: ADDRESS, address: { … } } }
- recipient: null
+ recipient: { name: Jan Kowalski, phone: "+48512345678", invoice: false, buyerName: null, nip: null }
- paymentConfirmation: null
+ paymentConfirmation: { id: PAY-9f21c7, method: PAY_DEFERRED, amount: { amount: 344750, currency: PLN } }   # = 329760 + 14990
- repricedTotals: null
+ repricedTotals: { …, delivery: { amount: 14990, currency: PLN }, totalWithDelivery: { amount: 344750, currency: PLN } }
- difference: null
+ difference: { productValue: { direction: same, amount: { amount: 0, currency: PLN } },
+               delivery: { direction: dearer, amount: { amount: 5000, currency: PLN } },        # 14990 − 9990
+               totalWithDelivery: { direction: dearer, amount: { amount: 5000, currency: PLN } } }   # 344750 − 339750
- order: null
+ order: { orderHash: "sha256:9f2c…", placedAt: "2026-11-26T10:00:00Z",
+          fulfilment: { processingId: OP-2026-0001, state: pending, duplicate: false } }
+ basketArchived: true
```

## Domain events

```yaml
# no event of the checkout lane marks the entry: the crossing is the basket lane's `go to checkout` command
- checkoutOpened: { checkoutId: CO-3f7a91c4, basketId: B-7f3a, revision: 7, contentDigest: "sha256:5c1e…" }
# board wording `delivery setuped` (item 1 of index.md §Input materials); the event is named for the domain, the capture's spelling is quoted in the provenance
- deliverySetUp:  { checkoutId: CO-3f7a91c4, methodCode: COURIER, locationKind: ADDRESS,
                    price: { amount: 14990, currency: PLN } }
# board wording `invoicing data picked`, written back through the CRM's `update contact data` (D11)
- recipientSaved: { checkoutId: CO-3f7a91c4, name: Jan Kowalski, invoice: false, buyerName: null, nip: null }
# board wording `ordered` — the only crossing into fulfilment, in the lane above the `crm` card
- ordered:        { checkoutId: CO-3f7a91c4, orderHash: "sha256:9f2c…", processingId: OP-2026-0001, state: pending }
```

Not emitted: `payment method picked` (board) — payment choice is out of this increment (D2); what remains is a confirmation (element 07, D15).

## Failure outcomes

| Failure | Checkout outcome |
|---|---|
| handover `revision` older than the one held | `HANDOVER_STALE`; nothing stored, state untouched (RULE-3). Unreachable from the wire in this increment: the basket hands over the revision it just stored (basket 09 §Failure outcomes) |
| handover for a `basketId` whose checkout is `confirmed` or `ordered` | refused in-process with `CHECKOUT_FROZEN` (RULE-13, Q-03-1): only an `open` checkout is re-priced, so the port answers that typed refusal instead of a receipt. It has no HTTP code of its own — no route carries a handover — and `HANDOVER_STALE` stays the stale-revision answer only (RULE-3, element 15 §Change list). For `ordered` the basket is already `archived` (RULE-11), so it never composes one; for `confirmed` the frozen order stands and the handover is refused while the retry is outstanding — and once a definite refusal has returned the checkout to `open` (D38) a newer handover re-prices it normally (D24) |
| chosen method not offered, or infeasible for the new content | `422 DELIVERY_METHOD_UNKNOWN` / `422 DELIVERY_METHOD_NOT_FEASIBLE`, the latter carrying element 09's own reason (`CONTENT_NOT_ELIGIBLE`); the choice is not stored, and a re-price clears an infeasible one (D24, element 11 §Guard reason codes) |
| `Confirm` while the guard fails | `422 CHECKOUT_NOT_READY` with `reasons[]` and `missing[]` from element 10 (D37); state stays `open` (RULE-9) |
| `Confirm` while a line carries no `productNumber` or `name` | `422 CHECKOUT_NOT_READY` with `OFFER_DETAILS_MISSING` among `reasons[]` (element 10 C5, element 11 §4 step 4); state stays `open`, no `placedAt` is minted and the payment port is not called |
| a `Confirm` concurrent with another `Confirm` in flight | `409 CONCURRENT_MODIFICATION` from the row's optimistic lock; the first transaction owns the row and the loser writes nothing (RULE-13, `@Version` — basket D62, element 11 §4) |
| the total moved after the render | `422 PRICE_CHANGED` with the difference; the customer confirms again against the revision they saw (RULE-5, element 11 step 3) |
| payment port unavailable | `503 PAYMENT_UNAVAILABLE`; state stays `open`, nothing crosses (element 07 §Failure outcomes, element 11 §4 step 5) |
| payment declined | `422 PAYMENT_DECLINED`; state stays `open`, the delivery and recipient are kept (element 07 RULE-6, Q-07-3, element 11 §Error advice) |
| confirmed amount other than the total | `422 PAYMENT_AMOUNT_MISMATCH` carrying `confirmed` and `total`; state stays `open`, nothing crosses (element 07 RULE-3, D22) |
| order incomplete by fulfilment's rules | `502 FULFILMENT_REFUSED` with `code: ORDER_INCOMPLETE` and `missing[]`; a **definite `4xx`**, so the checkout **returns to `open`** and the frozen order is discarded (RULE-13, D38), while the recipient, the delivery and the payment confirmation are kept. It is a defect the guard should have caught (element 06 RULE-4), but the customer is the one who can repair the named part, so the page lets them. The next `Confirm` composes a new order — new `orderHash`, new `placedAt` — and the payment port is asked again under the same `checkoutId` (D36) |
| `orderHash` reused for other content | `502 FULFILMENT_REFUSED` with `code: ORDER_HASH_CONFLICT`; a **definite `4xx`**, so the checkout **returns to `open`** and the frozen order is discarded (RULE-13, D38). The conflict clears itself on that path: the next `Confirm` mints a new `placedAt` and therefore a new `orderHash`, so the same content is submitted under a key fulfilment has never seen (element 06 RULE-1) |
| fulfilment refused the body before intake — another `4xx` | `502 FULFILMENT_REFUSED` with `code: REQUEST_REJECTED`; a **definite `4xx`**, so the checkout **returns to `open`** and the order is discarded (RULE-13, D38). Nothing was accepted, but the refusal is our defect and not the customer's, so the repair is a fix on our side: a re-confirm re-composes the same way and earns the same refusal — reported, never looped (element 12 §Answers) |
| fulfilment unavailable or timing out | `503 FULFILMENT_UNAVAILABLE`; the outcome is **unknown**, so the checkout **stays `confirmed`** and only the identical retry is allowed: `orderHash` and `placedAt` were minted once and stored, so the retry re-sends the same content and answers `200 duplicate` when the first call did land (RULE-12, RULE-13, D38, element 11 step 6) |
| basket archive fails after `ordered` | the order stands — RULE-10 forbids un-ordering; the archive is retried (Q-03-2) |

## Open questions

| ID | Question | Recommendation |
|---|---|---|
| Q-03-1 (**answered — D29, D38**) | May a newer handover re-price a checkout in `confirmed` or in `ordered`? No material covers a second handover (D25 covers the re-price of an `open` one). | **No.** While the checkout is `confirmed` the order is frozen and a handover is refused with **`CHECKOUT_FROZEN`** (RULE-13, D29), so nothing re-prices it; once a **definite** fulfilment refusal has returned it to `open` (D38) it re-prices normally under D24, with the recipient kept and the delivery re-validated. `ordered` never, for the same refusal: the basket is `archived` by then (D23) and RULE-10 forbids touching a frozen order. A concurrent write never reaches the question — the optimistic lock answers `409 CONCURRENT_MODIFICATION` (basket D62) |
| Q-03-2 | When the basket archive (D23) fails after fulfilment accepted the order, does the transition roll back? | **No.** The order is committed first and the archive is retried; the customer was told the order exists `[SRT 90]`, and RULE-10 forbids un-ordering what fulfilment already holds |
| Q-03-3 | Is `confirmed` persisted, or is it an in-flight marker around the `POST /orders` call? | **Persisted, and never a marker.** `confirmed` means the order is frozen and the call to fulfilment may be retried: the order with its `orderHash` and `placedAt` is stored before the call (element 11 §4 step 6) and every later `Confirm` replays steps 6–7 with it (RULE-12, RULE-13) — so the decision the customer already made must survive a restart, and the retry reads it instead of minting a second order. Concurrency is the row's optimistic lock, not the state (basket D62) |
| Q-03-4 | After a re-price, does the delivery estimate move to the newest handover's range? | **Yes** — it arrives inside every handover (basket 09 §Contract), it is not part of the handover's identity (basket D64), and it never reaches the order (element 06 RULE-5) |
| Q-03-5 | The archive port (D23) has no type: the basket's own `archived` state lives in a package-private enum the checkout cannot name (`BasketState.java:7`). What does the `kernel` port carry? **Answered** — `ArchivedBasket(basketId, checkoutId, orderedAt)` in `kernel`, implemented by the basket slice (RULE-11) | **`ArchivedBasket(basketId, checkoutId, orderedAt)`** — the basket the order closed, the checkout that closed it and when; the checkout already holds all three, and the basket needs nothing else to write its own state. The port stays one operation, `archive`, and the basket answers whether it had already been archived so a retry is a no-op |
