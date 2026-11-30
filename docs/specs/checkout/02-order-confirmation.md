# 02 — Customer → Order confirmation

**Role:** read-only receipt of one `ordered` crossing. The screen exists only when fulfilment has answered, so it reports an order
that already exists rather than one the customer is creating: `201` with `processingId` + `state: pending`, or `200` with
`duplicate: true` for the same `orderHash` (`docs/specs/fulfillment/12-order-handover.md:20-23`). It is the far end of the guarded
action of element 01 — `SRT 85`'s "terminal action to basically process the checkout" ends here, and no other command of the lane
reaches it.

**Actor:** `Customer` — the same logged-in customer who confirmed in element 01; no employee, no fulfilment actor reads this screen.

**Provenance:** **no material shows this screen.** The capture stops at `KUPUJĘ I PŁACĘ` and records no confirmation page —
`checkout.json` `notPresent[0]` "any validation, error or blocked-checkout message" and `notPresent[1]` "an order review step,
delivery-date confirmation step or payment-provider redirect"; the board lane `checkout process` carries the `ordered` crossing and
no view after it; the narration says only that the order is immutable from that point (`SRT 98`–`SRT 108`). Every string therefore
comes from D19's accepted value list, rows 14–20 — its two example **values** excepted (#15 and #16), which D31 replaces for this
screen; `processingId` and `state` from fulfilment's answer
(`docs/specs/fulfillment/12-order-handover.md:20-24`, RULE-4 at `:45`); the two `·`-joined lines from the prototype constant
`prototypes/.storybook/stories/checkout.stories.js:146-147`; and the paid total from element 11's `GET` (`paidTotal`) — the
checkout's own figure, equal to the re-priced total by D28. This is the one view with no
material behind it at all, so D19's acceptance — the operator's "remove all `(assumption)` labels - all accepted"
(`log.md` D19) — is the whole of its authority. The accepted artifact is `checkout.stories.js:292-314` with
`prototypes/shots/checkout-placed--default.png` and `prototypes/shots/checkout-duplicate--default.png`. The three strings of the
failure branch (VIEW-25) are the exception, and they come from decisions rather than from D19 because no capture shows an error
state: the message `Nie udało się złożyć zamówienia. Spróbuj ponownie.`, the retry label `SPRÓBUJ PONOWNIE` and the support label
`Numer zgłoszenia` are fixed by **D34** and **D38**, and no state of the gallery renders them — the gallery has no failure story.

## States → story map

Two states, both of this view; element 01 holds the other five stories.

| state | story id | what the customer sees | click leads to |
|---|---|---|---|
| the order exists, in fulfilment | `checkout-placed--default` | `Dziękujemy, zamówienie zostało złożone`; the `Zamówienie` card with `Numer zamówienia`, `Realizacja`, `Dostawa`, `Odbiorca`, `Zapłacono`; the `Co dalej` list of three | no control on the page itself — only the prototype strip's `duplicate confirm` link, because a repeated confirm is not an action of the page (VIEW-24) |
| the same confirm repeated | `checkout-duplicate--default` | the identical card and list, preceded by `Zamówienie zostało już złożone. Nie utworzyliśmy drugiego zamówienia.` | `WRÓĆ DO ZAMÓWIENIA` → `checkout-placed--default`, which is this checkout re-read (D35) |

## Data shown

| Field | Source | Rule |
|---|---|---|
| heading | D19 #14 | `Dziękujemy, zamówienie zostało złożone` |
| card heading | D19 #17 | `Zamówienie` |
| field labels | D19 #17 | `Numer zamówienia`, `Realizacja`, `Dostawa`, `Odbiorca`, `Zapłacono`, and `stan` beside the state |
| order reference | `CO-` + 8 hex, minted at the handover receipt (`services/shopping/src/main/java/shop/shopping/checkout/CheckoutService.java:47,69-70`); format `index.md` §Current code (`CO-<8hex>` row); value D31, which supersedes D19 #15 for this screen | `CO-8b2e4f10` — the reference of this screen's own checkout, `basketId B-5d09` (D31) |
| processing id | fulfilment's answer (`docs/specs/fulfillment/12-order-handover.md:20`); example value `docs/specs/fulfillment/02-order-processing.md:13`; value D31, which supersedes D19 #16 for this screen | `OP-2026-0003` |
| state | `docs/specs/fulfillment/12-order-handover.md:45` (RULE-4); D13 | `pending`, the only state this screen may render |
| delivery line | `checkout.stories.js:146` (the composition); element 01 VIEW-6 for the values; D21; D19 #17 for the label | `Allegro Delivery · Allegro One Box · Żwirki i Wigury 11 · dostawa jutro – kup do 17:50` |
| recipient line | `checkout.stories.js:147` (the composition); D14 for the values; D19 #17 for the label | `Michał Michaluk · Żwirki i Wigury 7/9 · 54-621 Wrocław · Polska` |
| paid total | element 11's `GET` field `paidTotal` (`11-checkout-http-api.md` §1, its row at `:99`), which equals element 08's `repricedTotals.totalWithDelivery` by construction — the confirmation is accepted only when its `amount` matches that total exactly (D22, D28); element 01 VIEW-13 for the rendering | `162,92 zł` = `162920` tenths of a grosz — the paid total of this screen's own checkout (D31) |
| `Co dalej` items | D19 #18; behaviour `SRT 98`–`SRT 108` | three items verbatim |
| duplicate notice | D19 #19 | `Zamówienie zostało już złożone. Nie utworzyliśmy drugiego zamówienia.` |
| back action | D19 #20 | `WRÓĆ DO ZAMÓWIENIA` |

## Display rules

Rule ids continue element 01's numbering — one id space for the two views, so a `VIEW-n` citation is unambiguous across the spec.

**VIEW-17 — The screen renders only when an order exists.** Its precondition is one of fulfilment's two accepting answers —
`201` with `processingId` + `state: pending`, or `200` with `duplicate: true` (`docs/specs/fulfillment/12-order-handover.md:20-23`); without one, no
`ordered` happened, the checkout never reaches its `ordered` state (D25: `open → confirmed → ordered`), and this screen must not
render (VIEW-25). D18 puts the screen in scope, D13 owns the crossing.

**VIEW-18 — The card is five rows and nothing else.** `Numer zamówienia`, `Realizacja`, `Dostawa`, `Odbiorca`, `Zapłacono`
(D19 #17). Above it the page carries only the heading `Dziękujemy, zamówienie zostało złożone` (D19 #14), and the layout is one
column: there is no summary, no basket and nothing beside the card in the column, so the summary renderer of element 01
(`prototypes/.storybook/stories/_ui.js:261`) is not used and `checkout.stories.js:156-173` renders the page.

**VIEW-19 — `Numer zamówienia` is checkout's reference, not fulfilment's.** `CO-` plus eight hex characters, minted when the
handover was accepted, so it exists before fulfilment is called and stays stable across a repeated confirm
(`CheckoutService.java:47,69-70`; `index.md` §Current code, `CO-<8hex>` row). It is never derived from `processingId` and never reused for a second order. This screen's own value is `CO-8b2e4f10` on `basketId B-5d09` (D31); the prototype's `ORDER` constant still renders D19 #15/#16's `CO-3f7a91c4` / `OP-2026-0001` (`checkout.stories.js:143-144`) and is the one artifact D31 leaves to re-point.

**VIEW-20 — `Realizacja` is the processing id and the state, both as fulfilment returned them.** `OP-2026-0003 · stan pending`
(D31 for the id, D19 #17 for the composition). The state is `pending` because fulfilment assigns it and nothing may be pre-assigned by the caller
(`docs/specs/fulfillment/12-order-handover.md:45`, RULE-4); the screen never renders a later state, because no material shows one and no view of carrier
states is in this increment.

**VIEW-21 — `Dostawa` and `Odbiorca` are one line each, composed from what the customer confirmed.** One delivery, one location,
one promise — `method · point · address · promise` (element 01 VIEW-6, D21); one recipient — `name · street · postal code · city ·
country` from the checkout-owned recipient, never a live CRM read (D14). The `·`-joined form itself is the prototype's
(`checkout.stories.js:146-147`) and D19 #17 fixes only the two labels; no per-shipment split exists, because the checkout carries
a single delivery (D21).

**VIEW-22 — `Zapłacono` is the checkout's paid total as the `GET` answers it, and it is the only money on the screen.** It renders
element 11's `GET` field `paidTotal` (`11-checkout-http-api.md` §1, its row at `:99`), which equals `repricedTotals.totalWithDelivery`
by construction: D28 accepts a confirmation only when its own `amount` matches that total exactly, so the paid figure is the `Razem`
the customer saw before confirming (element 01 VIEW-9) without a second number being compared. It is a checkout figure, never a
provider's and never fulfilment's: element 07 files the confirmed `amount` as "nowhere: it is compared with the checkout total and
kept beside it, never sent on" (`07-payment-confirmation.md:39`), and fulfilment carries no money (fulfilment D5, `index.md`
§Properties — prices stay in checkout). Rendering follows element 01 VIEW-13.

**VIEW-23 — `Co dalej` is three ordered items and the third is the immutability statement.** `Zamówienie trafiło do realizacji w
magazynie.` · `Powiadomimy Cię, gdy paczka będzie gotowa do odbioru.` · `Nie możesz już dodać produktów — złożone zamówienie jest
niezmienne.` (D19 #18). The third item is the screen's statement of the lane's core rule: from that point the order "is basically
immutable document" and in normal processing "we shouldn't add it anything on the order" (`SRT 98`, `SRT 99`), it is fulfilled as
it stands (`SRT 106`), and any change is a negotiation outside the system producing a different order (`SRT 100`–`SRT 108`;
`index.md` §Properties — the order is immutable once created).

**VIEW-24 — A repeated confirm shows this same screen with the duplicate notice and creates nothing.** The notice
`Zamówienie zostało już złożone. Nie utworzyliśmy drugiego zamówienia.` sits above the card and `WRÓĆ DO ZAMÓWIENIA` below `Co
dalej` (D19 #19, #20); every other field is byte-identical to VIEW-18, including `Numer zamówienia` and `processingId`. The
replay is answered from the **stored order reference** — the checkout keeps the frozen order's `orderHash`, `placedAt` and
fulfilment's `processingId` and `state` in its own row once the order exists (element 15 §Change list) — and never by calling
fulfilment again (`11-checkout-http-api.md` §4's `200`
row: "answered from the stored order reference, never by calling fulfilment again"; `CheckoutService.java:58-60` replays
the same receipt for the same handover digest; D25 gives `CheckoutProcess` no second `ordered` transition). Fulfilment's
`200 duplicate` is what makes the **other** path safe: the retry from `confirmed` re-sends the stored, byte-identical body and
is answered `200 duplicate` when the first call did land (element 12 §Answers, §Idempotency; `docs/specs/fulfillment/12-order-handover.md:20-23`, RULE-2; D13). The
duplicate path is therefore a **read** of what the checkout already holds, never a second `Order` and never a second call.
**`WRÓĆ DO ZAMÓWIENIA` re-reads that same checkout and goes nowhere else (D35).** The action issues one `GET
/checkouts/{basketId}` (element 11 §1), whose `state: ordered` answer is the body this screen renders; it is idempotent — the
same request any number of times answers the same receipt and changes nothing — and it never navigates to an order page or an
order list, because no view of either exists in this increment (§Absent by decision).

**VIEW-25 — With no accepting answer there is no confirmation screen: one message, one retry, and the checkout's own id.** If
fulfilment is unreachable, times out, or refuses, the handover is atomic (`docs/specs/fulfillment/12-order-handover.md:38-41`,
RULE-1), so no order exists on fulfilment's side and this view must not render (VIEW-17). Element 01 stays on screen instead with
**one non-technical message** — `Nie udało się złożyć zamówienia. Spróbuj ponownie.` — and the **support reference**
`Numer zgłoszenia` carrying the checkout's `checkoutId` (`CO-8b2e4f10` on this screen's checkout, D31). No upstream code, no
`missing[]` and no list of reasons reaches the page: the code is the operator's, the id is what the customer quotes (D34). What the
retry does is decided by the **kind** of the failure and never by the customer (**D38**, element 12 §Answers):

| fulfilment answered | checkout | the page |
|---|---|---|
| a **definite `4xx`** — `422 ORDER_INCOMPLETE`, `409 ORDER_HASH_CONFLICT`, any other `4xx` | **returns to `open`**: nothing was accepted, the frozen order is discarded, nothing will be re-sent | element 01 editable again, the customer repairs the data and confirms again; the next confirm composes a new order |
| a **`5xx`, a timeout, or a rejected credential** | **stays `confirmed`**: the outcome is unknown | element 01 read-only from the frozen choice, and its terminal action `SPRÓBUJ PONOWNIE` **re-sends the identical frozen order** — `placedAt` and `orderHash` included — which answers `200 duplicate` when the first call did land and lands on VIEW-24 (RULE-2) |

The message, the support reference and the absence of any code are the same in both rows, and neither row adds an automatic
retry: the call blocks the customer's request (`index.md` §Properties) and no SLO is claimed (`index.md` §Properties; element 12
§Timeout, blocking and retries). Neither row lets the customer see a confirmation screen for an order that does not exist.

## Absent by decision

- **No change control of any kind** — no address edit, no delivery-method change, no note, no cancel: after `ordered` the order is
  immutable and changes happen outside the system (`SRT 98`–`SRT 108`, `index.md` §Properties — the order is immutable once created). A screen that offered one would contradict
  the lane's core rule and fulfilment's contract, which has no `PATCH`, no `PUT`, no cancel
  (`docs/specs/fulfillment/12-order-handover.md:28-31`).
- **No payment method, no payment block** — D2 kept payment out and D15 made it a confirmation behind a port, so only its one
  observable effect, `Zapłacono`, appears.
- **No basket content, no item titles, no line prices** — fulfilment's payload carries `lines(productNumber, name, quantity)` and
  no money (`docs/specs/fulfillment/12-order-handover.md:16`), and no material shows an itemised receipt.
- **No discount block, no Smart! Monety, no `smartOffer` card** — D5, and D17 for the page family.
- **No order-list or order-history screen** — the CRM keeps "CRM history of orders for given customer" (`SRT 96`), and no view of
  it exists in this spec; `WRÓĆ DO ZAMÓWIENIA` therefore re-reads this checkout instead of leaving it (D35, VIEW-24).

## Failure and degraded states

| state | what the customer sees | citation |
|---|---|---|
| fulfilment unreachable, timing out, answering `5xx`, or rejecting our credential | not this screen: element 01 with the message `Nie udało się złożyć zamówienia. Spróbuj ponownie.`, the support reference `Numer zgłoszenia` = the `checkoutId`, and `SPRÓBUJ PONOWNIE` re-sending the identical frozen order — the checkout stays `confirmed` (a credential rejection is the carve-out from D38, element 12 §Why a refusal is split in two) | VIEW-25, D34, D38, `docs/specs/fulfillment/12-order-handover.md:38-39`, `index.md` §Properties — the call blocks the customer's request, and no SLO is claimed |
| fulfilment answers `422 ORDER_INCOMPLETE` or `409 ORDER_HASH_CONFLICT` (a definite `4xx`) | the same message and the same support reference, but the checkout **returns to `open`** (D38): element 01 is editable again, the frozen order is discarded, and the customer repairs the data — the refused part never becomes a confirmation | VIEW-25, `docs/specs/fulfillment/12-order-handover.md:20-23` (the `missing[]` paths) and `:38-39` (RULE-1, atomic); element 03 RULE-13, element 12 §Answers |
| the confirm is repeated after a successful handover | this screen plus the duplicate notice, same `processingId`, no second order | VIEW-24 |
| the CRM `ordered` report fails after the order exists | this screen, unchanged: the report is CRM information, not a condition of the order | `SRT 95`–`SRT 96`, D11 (port with fixture) → Q-02-1 |

## Open questions

| id | question | recommendation |
|---|---|---|
| Q-02-1 | the order exists but the CRM `ordered` report fails — may the screen show at all, and does the report block the crossing? | show the screen unchanged; `ordered` to the CRM is a report (D11, `SRT 95`–`SRT 96`), never a precondition of a completed order, and the retry belongs to the port's adapter |
| Q-02-2 (**answered — D35**) | `WRÓĆ DO ZAMÓWIENIA` names a destination no view of this increment provides | **D35: the action re-reads the same checkout** — one `GET /checkouts/{basketId}` (element 11 §1), idempotent, rendering the receipt the checkout already holds. It does not navigate to an order page or an order list, no such view exists here, and the label stays because D19 #20 fixed it (VIEW-24) |
| Q-02-3 (**answered — D34, D38**) | the copy, the placement and any retry for a fulfilment failure are in no material — `checkout.json` `notPresent[0]` records that the capture shows no error state at all | **D34: one non-technical message, a retry and the `checkoutId` as the support reference, and never a confirmation screen** (VIEW-25); **D38: the retry depends on the kind of failure** — a definite `4xx` returns the checkout to `open` for repair, a `5xx`/timeout keeps it `confirmed` and allows only the identical resend. No automatic retry anywhere (element 12 §Timeout, blocking and retries) |

Not open: the screen's existence (D18), the crossing's answers (D13, `docs/specs/fulfillment/12-order-handover.md:20-23`), the state it shows (RULE-4),
the amount it shows (D22, D28), the immutability statement (`SRT 98`–`SRT 108`, D25), the duplicate being a no-op (RULE-2,
`CheckoutService.java:58-60`), what a refusal shows and what its retry does (D34, D38), and where `WRÓĆ DO ZAMÓWIENIA` goes (D35).
