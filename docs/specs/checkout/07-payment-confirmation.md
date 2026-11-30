# 07 — PaymentConfirmation

**Role:** **Derived** — a computed result produced outside this context's decisions and immutable once produced: the answer a payment service gives about one checkout. It is *derived* and not a **Definition** because nobody designs or versions it and nothing freezes it (there is no editor and no publish step); it is not an **Editor** because the customer chooses nothing — payment choice left this increment entirely (D2) and the board's `payment method picked` is the one card of the lane that stays unused. It is not a **Process** either: it has no lifecycle, no transitions and no state — it is asked for, answered, and read once.

The confirmation is reached through a **port with a fake adapter** (D15): the checkout declares the operation, a fixture implements it in this increment, and a real payment adapter replaces the fixture without anything else moving.

Decisions `D<n>` are this folder's [`log.md`](log.md); `basket D<n>` is `docs/specs/basket/log.md`; `fulfilment spec.md D<n>` is `docs/specs/fulfillment/spec.md`. Speech is the authoritative `.srt` (D8).

**Definition:** the three facts a payment service states about one checkout — its payment id, the method it was paid with, and the amount it confirmed (D22). Only one of the three is order content.

**Provenance:** board lane `checkout process` (`docs/raw/ecommerce-eventstorming.jpg`, `index.md` §Input materials row 1) carries `payment method options`, `choose payment method`, `payment methods policy`, `payment method picked` — all of them removed by D2/D10; `[SRT 76]` "we present the payment options"; `[SRT 86-87]` the guarded action "we need to have all that matching"; D15 (port + fake), D22 (the three fields). No payment provider contract exists anywhere in the repository (`index.md` §Input materials row 13).

## Instance A — the confirmation that matches the checkout

```yaml
id: PAY-9f21c7                                          # the payment/service id (D22)
method: PAY_DEFERRED                                    # the method (D22)
amount: { amount: 344750, currency: PLN }               # the amount confirmed (D22)
```

Against the checkout of element 03 instance B, whose re-priced total is `344750` (`329760` product value + `14990` Courier = `344750`) — the amounts agree, so `Confirm()` may pass.

## Instance B — a confirmation for the wrong amount, refused

```yaml
id: PAY-9f21c8
method: PAY_DEFERRED
amount: { amount: 339750, currency: PLN }               # the handover total, not the re-priced one (D16, basket D31)
```

The two instances differ in one field only, and that is the point: `339750` is the handover's `totalWithDelivery`, computed with the basket's `delivery` of `9990`; the checkout's chosen delivery costs `14990` (element 04's configured Courier price, `14,99 zł`), so the total it must be paid is `344750` (D16): `329760 + 14990 = 344750`, against `329760 + 9990 = 339750`. The delivery moves by `14990 − 9990 = 5000`, and because the rows did not move the total moves by the same `5000`: `344750 − 339750 = 5000`. An amount confirmed for the old total therefore leaves the two numbers `5000` apart — in the fine unit, `5000` tenths of a grosz = `500` groszy = `5,00 zł` — and the `Confirm()` is refused (RULE-3); this is exactly the failure D22's amount exists to catch.

## Fields, and where each one comes from

| Field | Type | Source | Where it goes |
|---|---|---|---|
| `id` | string, opaque, non-blank | the payment service — minted by whatever answered | nowhere: it stays in the checkout as the record of the confirmation (RULE-2) |
| `method` | string, opaque, non-blank | the payment service | **the order**, verbatim as `payment.methodCode` — the one renamed field at the boundary (`Payment.java:12-15`) |
| `amount` | `Money` (`long amount` in tenths of a grosz + currency, `Money.java:36`) | the payment service — what it actually confirmed | nowhere: it is compared with the checkout total and kept beside it, never sent on (RULE-3) |

No fourth field is part of the payload: D22 named three, and a confirmation instant, a card label or a provider state would each be an invented member.

## Behaviour

- **Asked for** at `Confirm()` — the terminal, guarded action of element 03 (RULE-9 there, `[SRT 85-91]`) — with the checkout's own total after re-pricing, never the handover's (D16, basket D31), as the request `{ checkoutId, amount, currency }` (RULE-4, D36).
- **Answered once per attempt**, and read once: the checkout compares the `amount`, keeps the three fields, and passes only `method` on as `payment.methodCode` (RULE-2).
- **Discarded on refusal**: an unavailable service, a declined payment or a mismatched amount leaves the checkout `open` and the order uncomposed (RULE-5).
- **Replaced, never edited**, when the checkout is re-priced: the amount belongs to a total, so a new total needs a new confirmation (RULE-7).

## The port

```
PaymentConfirmations                      // package-private, implemented in this slice (D15)
    PaymentConfirmation confirm(PaymentRequest request)

PaymentRequest      { checkoutId, amount, currency }    // three members and no fourth: the id is the idempotency reference, for that amount (D36)
PaymentConfirmation { id, method, amount }              // the three fields of D22
```

It is a **secondary port**, not a cross-context contract port: this slice declares it and an adapter in this slice implements it, so it stays package-private — the same shape and the same reasoning as the basket's `OfferCatalog` (basket D57, `docs/arch/microservice-java-spring/code-structure.md:115`). Contrast the D23 archive port, which is a `kernel` contract port precisely because *another* slice implements it.

| Concern | Specification |
|---|---|
| Operations | exactly one: `confirm` — no refund, no cancel, no status poll, no callback in this increment (D2 deferred the provider) |
| Inputs | `checkoutId`, `amount`, `currency` — and **nothing else** (**D36**): no customer data, no recipient, no basket content, no method, no return URL. `amount` and `currency` are the re-priced `totalWithDelivery` written the way `Money` holds it (fine-unit `long` + the checkout's one currency), and `checkoutId` **doubles as the provider-side idempotency reference** — a repeated request for one checkout **and one amount** is one payment, never a second charge (**D36**, element 03 RULE-13). The reference is scoped to the amount it is given for: a request carrying another `amount` is another request, which is what keeps a re-priced checkout payable (RULE-7) |
| Output | one `PaymentConfirmation` with its three members present |
| Failure: **unavailable** | no answer at all — timeout, transport error, `5xx` from a real adapter. The port must surface it as a failure, never as a fabricated confirmation (D15's fake is the only implementation, and it is told to fail, not to guess) |
| Failure: **declined** | an answer that says the payment did not happen. Nothing about a decline is stored on the checkout: there is no decline state (RULE-6) |
| Failure: **amount mismatch** | an answer whose `amount` is not the requested total, compared in fine units (RULE-3, D28) — a currency difference is the same refusal, because no conversion exists (`Money.java:161`) |
| Units | **fine units only** — this repo's `long` in tenths of a grosz (`Money.java:80`, basket D34). The port answers fine units; a provider that answers **minor units** (grosze, cents) is converted **once**, in this element's adapter, before the answer reaches the comparison. Nothing else in the slice converts (RULE-3, D28) |
| Failure: **blank method** | an answer whose `method` is blank is a contract violation of the port: fulfilment would refuse the order it produced (`Payment.java:13-15`) |
| Determinism | the fake answers the **same** input with the **same** output: `id` derived from `checkoutId` (not random, no clock), `method` from configuration (D9's configured value, D15 replaced only D9's *mechanism*), `amount` echoed from the request unless the fixture is configured to answer another one so the mismatch path is exercised (the fault-injection shape of basket D38) |

## Domain rules

- **RULE-1 Three fields, no more.** A `PaymentConfirmation` carries `id`, `method` and `amount` (D22); `id` and `method` are non-blank and `amount` is a non-negative `Money` in one currency (`Money.java:36`, `Money.java:48-52`).
- **RULE-2 Only the method crosses.** The order carries `Payment(methodCode)` — the confirmation's `method`, and nothing else (`Payment.java:10-16`); `id` and `amount` never reach the order, because the order carries no money at all (fulfilment `spec.md` D5, element 06 RULE-5) and no payment reference is content of what was bought.
- **RULE-3 The confirmed amount must equal the checkout total.** The amount check is **the gate of record at element 11 §4 step 5** (the confirm sequence) — `payment.amount = total`, exactly, same currency, no tolerance, no rounding — and not a guard condition: element 10 declares C1–C5 only and excludes payment explicitly (§Not conditions), so no condition of it can be satisfied on a `GET` read. This element states the port's side of it: the comparison happens in **fine units** (D28) — this repo's `long` in tenths of a grosz (basket D34), `amount` against `repricedTotals.totalWithDelivery` (element 03), both already in that unit, so it is one `long` equality on one currency; `Money`'s half-up rounding (`Money.java:124-128`) is the rendering step and never enters it, and `Money.java:80` is the scale it holds both sides at. A provider amount given in **minor units** (grosze, cents) is converted **once**, inside this element's adapter, before it reaches the comparison — nothing else in the slice converts (D28). Any difference refuses the confirmation and no order is composed; neither step adds a tolerance the other one lacks.
- **RULE-4 No choice, no list, no customer data — one request of three members** (D2, D10, D17 — the register owns the decision, this element only inherits its consequence): the method is whatever the service answered, and the request that asks for it carries `checkoutId`, `amount` and `currency` and no fourth member (**D36**). No method is asked for, so nothing can choose one; and since the provider is deferred (D2) while the charge is real, `checkoutId` is the **provider-side idempotency reference** — the key under which a repeated request for the same checkout **and the same amount** is the same payment, which is what makes a released-and-retried confirm (element 03 RULE-13, D38) safe to ask again.
- **RULE-5 A confirmation is a precondition of `ordered`.** The re-pricing, the guard and then the confirmation must all pass before anything crosses `[SRT 86-91]`, "it is important that we validate everything" — a confirmation is a required input of the terminal action, never an afterthought beside it (D15). It is also the **freeze point** (element 11 §4 steps 4 → 5): a refusal at it leaves the checkout `open`, because the content is frozen only after it succeeds, and the order — composed at step 6 with its `orderHash` and with `placedAt` at the instant the guard passed (element 06 RULE-11) — is stored before `POST /orders` in the same transaction as that freeze (element 03 RULE-13, element 11 §4 step 6).
- **RULE-6 Derived and immutable.** The checkout reads the three fields and changes none of them; there is no `declined` state and no partial confirmation. A second attempt is a new **request**, not necessarily a new payment: under D36 the same three members ask about the same payment, so an identical retry is answered with the same `id`, the same `method` and the same `amount`, and the checkout stores what answered. What this rule forbids is an *edit* of the stored confirmation — no field of it is ever rewritten, and a declined or mismatched answer stores nothing at all.
- **RULE-7 A re-price invalidates the confirmation, and a new amount is a new request.** The amount belongs to a total (D16 replaced the handover's `delivery` with the chosen method's price, basket D31 re-prices the rows), so a confirmation held for an older total is refused by RULE-3 and the checkout asks again after the re-price. **The request's identity is its three members** (D36): asking for another amount under the same `checkoutId` is a new request and never a replay of the old one, so an adapter keys its replay protection on the reference **and** the amount it was given for. A provider that answered a re-priced request with the first confirmation would hand back the old amount, RULE-3 would refuse it, and the checkout could never be paid — the fake shows the shape that avoids it (`amount` echoed from the request, `id` from `checkoutId`, §The port).
- **RULE-8 The fake is deterministic and the method is configuration.** The fake adapter answers the same request identically (`id` from `checkoutId`, `amount` echoed) and takes its `method` from configuration — the value D9 introduced, now consumed by the fake instead of by the order composition. Nothing in the checkout or in the order hardcodes a method code (RULE-4, D22).

## State diff — the checkout's `open` → `confirmed`

This element has no state of its own; the diff below is the **checkout's** middle transition (D25), shown here because the
confirmation is what produces it (element 11 §4 step 5) and because element 03's instances sit at the two ends (`open`,
`ordered`). Element 03 owns the transition; this is its only instance.

```diff
  state: open
+ state: confirmed
  repricedTotals: { …, totalWithDelivery: { amount: 344750, currency: PLN } }
- paymentConfirmation: null
+ paymentConfirmation: { id: PAY-9f21c7, method: PAY_DEFERRED, amount: { amount: 344750, currency: PLN } }
+ order: { orderHash: "sha256:9f2c…", placedAt: "2026-11-26T10:00:00Z" }   # composed at step 6, stored before POST /orders; no receipt yet (element 03 RULE-13, element 12 §Idempotency)
```

Instance B is never stored: a confirmation whose amount differs from the total is refused (RULE-3), so the state stays `open`, `paymentConfirmation` stays `null` and no order is composed (RULE-5) — the mismatch is an attempt, not a value. A confirmation held before a re-price is dropped when the total moves, because the amount belonged to the old total (RULE-7).

## Domain events

`PaymentConfirmation` emits none. The board's `payment method picked` is not emitted in this increment (D2, RULE-4); the confirmation is a step inside `Confirm()`, and the event that records the outcome is element 03's `ordered` — emitted only when the confirmation passed.

## Failure outcomes

| Failure | Checkout outcome |
|---|---|
| the port is unavailable (timeout, transport error, `5xx`) | `503 PAYMENT_UNAVAILABLE`; `Confirm()` refused, state stays `open`, no order, nothing crosses (RULE-5, `[SRT 90-91]`, element 11) |
| the payment is declined | `422 PAYMENT_DECLINED`; `Confirm()` refused, state stays `open`, no order, nothing crosses (RULE-6, Q-07-3, element 11 §Error advice). Delivery and recipient are kept (they are not payment data, D14, D24) |
| the confirmed `amount` differs from `repricedTotals.totalWithDelivery`, compared in fine units | `422 PAYMENT_AMOUNT_MISMATCH` carrying `confirmed` and `total`; refused by RULE-3, whether the answer is the handover's total, `0`, or any other number (element 11, D28) |
| the confirmed `amount` is in another currency | refused — no conversion exists (`Money.java:161`, `CURRENCY_MISMATCH`); this is the same refusal as a mismatch |
| a confirmation held before a re-price is offered to a re-priced checkout | refused by RULE-7 and RULE-3; the checkout asks again |
| the answer carries a blank `method` | the port's contract is violated; the order must not be composed, because fulfilment would answer `422 ORDER_INCOMPLETE` with `payment.methodCode` (`Payment.java:13-15`) |
| the fake is unreachable inside a test | the fixture must be told to fail rather than be absent, so the refusal path has its own assertion (basket D38's fault-injection precedent) |

## Open questions

| ID | Question | Recommendation |
|---|---|---|
| Q-07-1 (**answered — D36**) | What does the request carry beside the total? D22 fixes the answer only. | **`checkoutId`, `amount`, `currency` and nothing else** (D36): `checkoutId` is the provider-side idempotency reference, so a repeated request for one checkout is one payment, and no customer data, basket content, method or return URL leaves this slice for a provider nobody has contracted (D2). The port widens when a real provider lands, and that widening is a new decision, not an adapter detail |
| Q-07-2 | Where does the fake's `method` come from — configuration or a constant inside the fake? | **Configuration** (`checkout.payment.method-code`, default the value D9 introduced): a constant in a fixture would hardcode a provider method name that no material carries, and D9's intent is a configured default, not a chosen method |
| Q-07-3 | Element 11 named `503 PAYMENT_UNAVAILABLE` and `422 PAYMENT_AMOUNT_MISMATCH` but **no code for a decline**, and `ShoppingException.Error` has no payment constant at all (`ShoppingException.java:40-57`). What answers a declined payment? | **Answered — `422 PAYMENT_DECLINED`**, adopted by element 11 (§Error advice, `11-checkout-http-api.md` §4 status table): a decline is the customer's own outcome and must not be a `5xx`, while the unavailable case must not be a `4xx`, so the port's three failure modes map one-to-one onto three wire codes. **Still open:** the matching `ShoppingException.Error` constant, added by element 11 §Error advice with the others |
| Q-07-4 | Does a declined confirmation keep the delivery and recipient on the checkout, or reset them? | **Kept.** They are not payment data (D14), and D24's rule that a re-price keeps the recipient rather than discarding the customer's work points the same way — a failed payment must not cost the customer the form |
