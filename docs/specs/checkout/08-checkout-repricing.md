# 08 — CheckoutRepricing

**Role:** **Derived** — a calculation: pure, stateless, stores nothing, emits no event. It reads the handover the basket
composed and a current offer read, and answers what the customer would pay *now* and how far that is from what the basket
handed over. It is the checkout's half of the basket's promise that its price is a snapshot, not an authority (basket HAND-5,
**D31**); run it twice on the same inputs and the same numbers come out.

**Provenance:** basket **D31** — "the checkout slice re-prices the handover and reports the difference" — carried into
`docs/specs/basket/09-checkout-handover.md` as HAND-5. The capture is the arithmetic this element has to reproduce:
`Wartość produktów 162,92`, `Dostawa 10,49 struck → 0,00`, `Razem 162,92`, `oszczędzasz 10,49`
(`checkout.json checkout.summary`), with `checkout.json derivedChecks.arithmetic` stating "10,49 struck delivery − 0,00
charged = 10,49". The delivery half is **D16**: the chosen method's price **replaces** the handover's `totals.delivery` and the
delta is the reported difference.

**Definition:** `Reprice(handover, offerReads, chosenMethod)` → per line the current unit price and line total, then
`productValue`, `delivery`, `totalWithDelivery` and the signed difference against the handover's `totals`.

## Inputs / Output

| Input | Origin | Source |
|---|---|---|
| `selection[]` — `offerId`, `seller`, `quantity`, `currentPrice`, `discount`, `lineTotal`, `availability` | Business concept (payload) | `services/shopping/src/main/java/shop/shopping/kernel/Handover.java:82` — `seller` is a required member (`:84,93`), so every row carries one |
| `totals` — `productValue`, `discountValue`, `delivery`, `totalWithDelivery` | Business concept (payload) | `Handover.java:113` |
| `currency` | Business concept (payload) | `Handover.java:43` — one currency per basket, never converted |
| current price **and discount** per `offerId` — a pair, `removed`, or a failed read | Integration | element 14, the offer price read (`14-offer-price-read.md` §Port: `currentPrice` and `discount` arrive together) |
| chosen method price | Business concept (configuration entry) | element 04 `price`; D16 |

| Output | Values | Meaning |
|---|---|---|
| `RepricedLine` | `offerId`, `productNumber`, `name`, `seller`, `quantity`, `handoverPrice`, `currentPrice`, `discount`, `lineTotal`, `state` | the pure repricing type, not a wire type of its own: its members are exactly the per-line fields element 11's `GET` answers (`11-checkout-http-api.md` §1 `lines[]`), so nothing is computed that never surfaces and nothing surfaces that is not computed. `seller`, `quantity` and `handoverPrice` come from the handover row and are present on **every** line — `seller` is a required member there (`kernel/Handover.java:84,93`); only `productNumber` and `name` are gated on an answering read, so a `stale` or `unavailable` row has neither (`14` §Port, `14-offer-price-read.md:46-50`). `productNumber` is the read's product number when the provider stated one and the offer's number when it did not (§`productNumber` below). `currentPrice` and `discount` are **one observation** (see §Formula) — the snapshot's pair when the read answered, the handover's pair when it did not. `state` ∈ `repriced` \| `stale` \| `unavailable`; the state carries the staleness, never a missing number (element 14 §Failure). **No per-line `difference`:** the checkout's `difference` has exactly three components (element 03 RULE-5) and a line's movement is read off `handoverPrice` against `currentPrice` |
| `productValue` | `Money` | the sum of the line totals — RULE-1 |
| `delivery` | `Money` | the chosen method's price, or the handover's `totals.delivery` while no method is chosen — RULE-5 |
| `totalWithDelivery` | `Money` | `productValue + delivery` — the amount the payment confirmation is compared against (D22) |
| `difference` | `{ productValue, delivery, totalWithDelivery }`, each `{ direction, amount }` | direction ∈ `cheaper` \| `dearer` \| `same`; `amount` is a non-negative `Money` — RULE-6 |
| `discountValue` | `Money` | passed through from `handover.totals.discountValue` unchanged — no discount source exists here (D5) |
| `blocked` | boolean + the offer ids whose order line cannot be composed | true when a line is `unavailable` (removed) or `stale` because the read *failed* — both leave no `productNumber`/`name` (`14` §Port). The guard refuses it as `OFFER_DETAILS_MISSING` (element 10 C5), which element 11 turns into `422 CHECKOUT_NOT_READY` — RULE-3, RULE-4 |

Every amount is a `Money` in tenths of a grosz (`services/shopping/src/main/java/shop/shopping/kernel/Money.java:36`, basket
D34): `162,92 zł` is `162920`.

**`productNumber` is the catalogue's when the read states one, and the offer's number when it does not.** Element 04's
`identity.product_number` is optional and is never filled in from the offer number (`04-offer-content.md` §Fields, browsing C11),
so the one substitution happens here, on the line: a `repriced` or a `stale` row carries the read's product number when the
provider stated one and `offerId` otherwise. The guard is gated on the identifier being present at all (element 10 C5), never on
which of the two it holds — an absent `productNumber` is still what blocks a failed or removed read (RULE-3, RULE-4).
**The consequence, disclosed rather than hidden:** fulfilment resolves a *product* number
(`services/fulfillment/src/main/java/shop/fulfillment/kernel/OrderLine.java:12-21`) and refuses a line only when the number is
blank, so a fallback row posts an offer number where a product number is expected and nothing on the other side notices. Only a
provider that states its product number makes the two agree, which is why element 14's read exists and why an unstated one is a
fact worth naming here rather than silently back-filling it into the catalogue's field.

**One shape with element 03.** `CheckoutProcess` keeps exactly these three components under exactly these names —
`repricedTotals { productValue, discountValue, delivery, totalWithDelivery }` and `difference { productValue, delivery,
totalWithDelivery }`, each with a `direction` and a non-negative amount
(`docs/specs/checkout/03-checkout-process.md` §Instance B, its RULE-5) — and element 06 maps none of them into the order
(`docs/specs/checkout/06-order.md` RULE-5). The `direction` exists because a cheaper difference cannot be stored as a negative
amount (`Money.java:48-52`). One shape, two documents: the calculation answers it, the state document records it.

## Formula

```text
Reprice(handover, reads, method?) =
    for line in handover.selection
        r = reads[line.offerId]
        case r of
          priced(p, d)         -> state = repriced,    currentPrice = p,
                                  discount = d,         lineTotal = p × line.quantity
          failed, foreignCurrency
            , notListed        -> state = stale,       currentPrice = line.currentPrice,
                                  discount = line.discount,   lineTotal = line.lineTotal
          removed              -> state = unavailable, currentPrice = line.currentPrice,
                                  discount = line.discount,   lineTotal = 0   # RULE-4: not purchasable

    handoverPrice = line.currentPrice for every line        # what the basket showed, never overwritten

    productValue = sum over lines: lineTotal                    # exact integers in fine units, no rounding
    delivery     = method.price            when a method is chosen        # D16 replaces the handover's rate
                 = handover.totals.delivery otherwise
    totalWithDelivery = productValue + delivery

    difference.productValue = productValue − handover.totals.productValue
    difference.delivery     = delivery     − handover.totals.delivery
    difference.totalWithDelivery = totalWithDelivery − handover.totals.totalWithDelivery

    blocked = ids of lines that are unavailable, or stale with no identifiers    # RULE-3, RULE-4
```

**`currentPrice` and `discount` are one observation.** The read answers both about the same offer id, so they move together: a `repriced` row carries the snapshot's pair, a `stale` or `unavailable` row keeps the handover's pair (`14` §Port — an absent component falls back to the last known value). `discountValue` is the one amount this element does **not** take from the rows: it stays `handover.totals.discountValue` unchanged (D5, RULE-1), because checkout holds no discount rule and never re-sums what the basket discounted — a re-priced pair beside an unchanged total is two different questions (what a row is discounted now, what the basket reported), never one number derived from the other.

`difference` is **signed** and `Money` may never hold a negative amount (`Money.java:48-52`, RULE-6), so every difference is the
pair `{ direction, amount }`: the sign becomes `cheaper` / `dearer` / `same` and `amount` stays non-negative. A `stale` line
contributes `0` to all three differences, so for a handover whose own totals agree with its own lines — every row below, and
every handover the basket can hand over, since element 04 sums those lines — the identity `difference.totalWithDelivery =
difference.productValue + difference.delivery` holds. When a handover's totals disagree with its lines the two sides diverge,
and that divergence is a defect in the payload the identity is there to expose (Recommendation 1).

**Units, precision, rounding.** All arithmetic is integer arithmetic in fine units — tenths of a grosz for PLN — and no step
rounds (basket 03 RULE-3/RULE-4/RULE-5). The comparison with the payment confirmation's `amount` (**D22**) stays in those same
fine units: **exact, same currency, no tolerance, no rounding at the comparison** — nothing in this element compares in minor
units. A provider that states an amount in minor units (grosze) is converted **once**, in element 07's adapter, before the
amount reaches the comparison (`07-payment-confirmation.md` §The port; **D28**). Rounding happens **once**, at the one
boundary that presents an amount: the `pl-PL` text (`Money.toMinor()`, `Money.java:124`). The difference's **direction** is
always decided in fine units, never on rounded values, so a `dearer` answer never appears together with a `0,00 zł` amount by
accident.

**`totalWithDelivery` is the figure of record; the components are rendered from it.** Rounding each component independently
can miss the rounded total by one grosz — `productValue 164885` and `delivery 10495` render `164,89 + 10,50 = 175,39`, while
their sum `175380` renders `175,38` — so the page must not add two independently rounded numbers and print a third. The
delivery is rendered last, as `rounded(totalWithDelivery) − rounded(productValue)`, which makes `Wartość produktów + Dostawa`
equal `Razem` on every page and keeps the number the customer pays the number the confirmation is compared against (D22).
`pl-PL` rendering in this element omits the currency code (`164,88`, every amount is PLN per basket 03 RULE-2); prose spells
`164,88 zł`.

## Branches — every way an offer read can answer

The read is element 14's port, and it already answers in exactly three classes per requested offer id: a price, a failed read,
or `removed` — an id a successful answer omits is `removed` with `stale: false`, "a fact, not a failure"
(`docs/specs/checkout/14-offer-price-read.md` §Port, §Failure). This element decides what each class costs the customer, and
there is no fourth class: an answer the port cannot place is a defect there, because the classification decides whether the
customer may pay.

| Branch | Answer for the id | Line state | Effect |
|---|---|---|---|
| B-1 | `priced(price, discount)` | `repriced` | the pair replaces the handover's, the difference is reported |
| B-2 | `failed` — timeout, `5xx`, `401`/`403`, an unreadable body | `stale` | the handover's price and discount are kept, so the line moves nothing and none of the three differences moves with it; the identifiers did not come with the read, so this line cannot be composed and `blocked` names it (RULE-3) |
| B-3 | `priced` in another currency | `stale` | the handover's price and discount are kept, so the line moves nothing, and nothing is converted (basket 03 RULE-2, basket D63) — but the read *answered*, so `productNumber`/`name` are present and this line is composable (RULE-3) |
| B-4 | `removed` — an explicit removal, or an id a **successful** answer omits (`14` §Port) | `unavailable` | the line contributes `0`, the totals are computed over the answering rows, and `blocked: true`: the confirm refuses `OFFER_DETAILS_MISSING` (element 10 C5), because an offer the read did not answer for has no `productNumber` (`14` §Port, `docs/specs/checkout/12-order-handover.md` §What we send — the `lines[].productNumber` and `lines[].name` rows) (RULE-4) |

**Why an omission is `removed` and not `stale`.** The two states differ in what they let the customer do, so the boundary is drawn on
*who failed*: a failed **read** leaves a price the customer was already shown, while a successful read that does not carry the
offer is evidence the offer is no longer for sale. Treating omission as `stale` would let a deleted offer pass re-pricing as a
purchasable line at its old price — the one outcome the guarded action exists to prevent (`[SRT 86-91]`). The fail-closed
precedent is the basket's: a removed offer is `unavailable` and blocks (basket 06 A3, D26, D33).

**RULE-3 diverges from the basket deliberately.** In the basket a failed read means `unavailable` and blocks the handover
(basket 06 A4, basket D26), because the basket has no price it may trust. Checkout does: the handover price is what the customer
was already shown, so the honest answer is that price plus a `stale` mark, and the difference stays `same 0` — the customer
never sees a price movement invented by an outage, and the retry is the next confirm. The order-side block stays where it
belongs, on the missing identifiers (element 14 §Port), not on the money. The divergence is recorded here so nobody "fixes" it
back.

## Variants and configuration

| Variant | Selected by | `delivery` | Configuration source |
|---|---|---|---|
| `handover-rate` (**default**) | no method chosen yet | `handover.totals.delivery` | the payload, `Handover.java:113` |
| `chosen-method` | `CheckoutProcess.delivery` holds a choice (element 03) | that method's `price` | element 04 `price`; **D16** |

No third variant exists: no rate table and no distance (D3), no free-delivery threshold (basket D23), no discount of any kind
in this increment (**D5**). The selector is the presence of the choice, evaluated once before the sum.

## Executable scenarios

Base handover — the basket capture (`docs/specs/basket/02-basket.md` instance A, `docs/specs/basket/04` S1):
`OF-1001 99890 × 1`, `OF-1002 64990 × 1`, `totals.productValue 164880`, `totals.delivery 9990`,
`totals.totalWithDelivery 174870` (`174,87 zł`, the basket's `Razem z dostawą`). Amounts are fine units; `→` shows the
rendered `pl-PL` text, currency omitted because every amount is PLN.

| # | offer reads | chosen method price — `10490` and `9990` are **scenario entries configured at** those amounts, not shipped prices (the catalogue charges `0` and `14990`, and strikes only the first — `04-delivery-method.md:78-85`, D26, D32) | `productValue` / `delivery` / `totalWithDelivery` | `difference.productValue` / `.delivery` / `.totalWithDelivery` | expected |
|---|---|---|---|---|---|
| RP-1 | both unchanged | `10490` (a scenario entry configured at `10,49 zł`, dearer than the handover's delivery) | `164880` / `10490` / `175370` → `164,88` / `10,49` / `175,37` | `same 0` / `dearer 500` / `dearer 500` | D16 in the cheapest form: the method's 10,49 replaces the handover's 9,99 and the customer is told `+0,50 zł` |
| RP-2 | both unchanged | `0` (the capture's charged `smartPrice` 0,00) | `164880` / `0` / `164880` → `164,88` / `0,00` / `164,88` | `same 0` / `cheaper 9990` / `cheaper 9990` | a `0,00 zł` delivery is an amount, not an absence; the delta against the handover is `−9,99 zł` |
| RP-3 | `OF-1002 → 63030` | `10490` | `162920` / `10490` / `173410` → `162,92` / `10,49` / `173,41` | `cheaper 1960` / `dearer 500` / `cheaper 1460` | a price drop and a dearer method at once; the total difference is the sum of the two |
| RP-4 | `OF-1002 → 63030` | `0` | `162920` / `0` / `162920` → `162,92` / `0,00` / `162,92` | `cheaper 1960` / `cheaper 9990` / `cheaper 11950` | reproduces `checkout.json` exactly: `Wartość produktów 162,92`, `Dostawa 10,49 struck → 0,00`, `Razem 162,92`; the capture's `oszczędzasz 10,49` is the method's own configured `listPrice` struck beside its `price` (D32), not this element's `−11,95 zł` |
| RP-5 | `OF-1001` read **fails**, `OF-1002 → 63030` | `10490` | `162920` / `10490` / `173410` → `162,92` / `10,49` / `173,41` | `cheaper 1960` / `dearer 500` / `cheaper 1460` | `OF-1001` is `stale` at `99890`, so it moves nothing and the numbers equal RP-3 — and `blocked: true` names `OF-1001`, because an unread offer has no `productNumber`: the confirm refuses `OFFER_DETAILS_MISSING` (element 10 C5), no price change is claimed (RULE-3) |
| RP-6 | `OF-1002` is `removed` (explicitly, or omitted from a successful answer) | `10490` | `99890` / `10490` / `110380` → `99,89` / `10,49` / `110,38` | `cheaper 64990` / `dearer 500` / `cheaper 64490` | `OF-1002` is `unavailable` and keeps nothing in the totals — its `lineTotal` falls to `0`, so the three differences carry the whole `64990`; `blocked: true` names it, the totals cover the one readable row, and the order cannot be composed — no `productNumber` for that line — so the confirm refuses `OFFER_DETAILS_MISSING` (element 10 C5, RULE-4) |
| RP-7 | `OF-1002` answers in **EUR** | `10490` | `164880` / `10490` / `175370` → `164,88` / `10,49` / `175,37` | `same 0` / `dearer 500` / `dearer 500` | `OF-1002` is `stale` at `64990`, nothing is converted (basket 03 RULE-2, D63); the numbers equal RP-1 by construction |
| RP-8 | `OF-1002 → 64995` (a tenths digit — admissible by `Money`, absent from every capture) | `9990` | `164885` / `9990` / `174875` → `164,89` / `9,99` / `174,88` | `dearer 5` / `same 0` / `dearer 5` → `0,01 zł` | the single half-up step: `164885` fine = `16488,5` groszy → `16489`, `174875` → `17488`, and `16489 + 999 = 17488`. The direction stays `dearer` although `+5` fine units is half a grosz; where independent component rounding *would* disagree with the total, RULE-7's derived-component rule keeps the page consistent. It is also the row where Q-08-2's fine-unit comparison matters: `174875` has no grosz representation, so the half grosz the page rounds away is never rounded away from the comparison |
| RP-9 | both unchanged | none chosen | `164880` / `9990` / `174870` → `164,88` / `9,99` / `174,87` | `same 0` / `same 0` / `same 0` | the `handover-rate` default variant: before a method is chosen nothing is replaced and the customer sees exactly the basket's total |

**The two non-shipped charged prices are scenario entries.** `10490` and `9990` in the chosen-method column are **scenario entries
configured at** those amounts, never a price a deployment charges: the catalogue holds exactly two configured entries —
`ALLEGRO_ONE_BOX` charged `0` and `COURIER` charged `14990` (`04-delivery-method.md:78-85`, D26) — so no reader may take `10,49 zł`
or `9,99 zł` for a shipped **charge**. `10,49 zł` is a shipped figure all the same, as `ALLEGRO_ONE_BOX`'s configured `listPrice`:
it is the number the page strikes out, never a number any total, difference or confirmation is computed from (**D32**, element 04
RULE-2). RP-2 and RP-4 use the shipped `0`; RP-8's `9990` is the handover's own rate put into a
scenario entry, which is why its `difference.delivery` stays `same 0` (`9990 − 9990 = 0`).

The `63030` in RP-3…RP-5 is a **decomposition, not a capture**: `checkout.json derivedChecks.ambiguities` records that the
checkout screen shows `162,92` for `2 produkty` while the basket capture shows `164,88` for the same two items, with no line
prices on the checkout screen. `63030` is the one value that makes the lines sum to the captured `162,92`
(`99890 + 63030 = 162920`), and it is the only illustrative number in the table.

`174875` in RP-8 (and `175380` in the rounding illustration) is the **only** kind of value here that leaves the grosz: no captured,
configured or basket-computed amount carries a tenths digit, which RP-8 states. When one does, the exact fine-unit comparison of
**D28** refuses the confirm instead of rounding the half grosz away — a confirmation for the displayed `174,88` converts to
`174880` fine units in element 07's adapter, misses `174875` by `5`, and answers `422 PAYMENT_AMOUNT_MISMATCH`
(`07-payment-confirmation.md` §The port, element 11 §4 step 5). The page still renders the half-up figure; nothing rounds it
back into the money that is compared.

## Domain rules

- **RULE-1 The handover is read, never written.** Repricing takes a `Handover` value (`Handover.java:43`), answers a
  `Repricing` value and returns: the payload is immutable, nothing is persisted, no stock is reserved, no checkout state
  moves, and the basket is not cleared either (basket HAND-6, D19). `productValue` is the sum of the **line totals**, never
  re-derived from `currentPrice × quantity − discount` (basket RULE-8's ban on re-deriving is carried here).
- **RULE-2 One read per line, one of three answers, over this handover.** Every `selection[]` entry gets exactly one answer
  from element 14's port and that answer is `priced`, `failed` or `removed` — a fourth, unclassified answer is a defect in the
  port, never a fourth line state. Re-pricing never asks twice, never broadens the read to offers the handover did not select,
  and never re-reads the basket.
- **RULE-3 A failed read keeps the handover price, and the line still cannot be posted.** The line is `stale` and keeps the handover price, so nothing moves in any of the three differences (element 14 §Failure: a price that could not be read is never reported as a change) and the page never invents a
  price movement. What it cannot do is compose an order line from it: a failed read leaves `productNumber` and `name` absent
  (`14` §Port), element 12 requires both (`docs/specs/checkout/12-order-handover.md` §What we send — `lines[].productNumber`, `lines[].name`) and fulfilment answers `422 ORDER_INCOMPLETE` without
  them, so the confirm refuses `OFFER_DETAILS_MISSING` (element 10 C5 → `422 CHECKOUT_NOT_READY`, element 11 §4) and the
  checkout stays where it was — a refusal the customer clears by retrying once the catalogue answers. An answer in another currency is the same `stale` with the identifiers present, hence the same
  price and no block.
- **RULE-4 A removed offer cannot be bought, and an omission counts as removed.** The line is `unavailable`, contributes `0`,
  and the checkout is `blocked`: totals are answered over the answering rows so the page can show what is left, but no order
  line can be composed for it: `productNumber` and `name` come only with an answer about the offer (`14` §Port: "absent when
  the read did not answer"), and element 12 requires both (`docs/specs/checkout/12-order-handover.md` §What we send — the same two rows). **It is one guard condition**: element 10 C5 `OFFER_DETAILS_MISSING`, the same one RULE-3 raises
  (`14` §Port) — a removal is a fact about an offer, and the customer meets it as a refusal they clear by retrying once the
  catalogue answers; the checkout stays where it was (element 03). The omission shape is the likelier
  form of a deleted offer, which is why it must never read as a purchasable `stale` line.
- **RULE-5 The chosen method's price replaces the handover's delivery — it is never added to it** (D16). `difference.delivery`
  is the whole of that delta; adding the two would double-charge a delivery the basket already charged once.
- **RULE-6 A difference is a direction plus a non-negative amount.** `Money` has no negative state (`Money.java:48-52`,
  basket 03 RULE-6), and a checkout that reported `−11,95 zł` would have to violate the money type to do it.
- **RULE-7 Rounding is applied once, to present an amount; `totalWithDelivery` is the figure of record.** The `pl-PL`
  rendering is the only place an amount becomes minor units (`Money.toMinor()`, `Money.java:124`). The comparison with the
  payment confirmation's `amount` (D22) never leaves the fine unit: it is exact, in the one currency, with no tolerance and no
  rounding, so nothing here compares a rounded number — a provider stating minor units is converted **once**, in element 07's
  adapter, before the comparison (§Formula, "Units, precision, rounding"; element 07 §The port; **D28**). No intermediate value is rounded, and the rendered
  components are derived from the rounded total — `delivery` last, by subtraction — so no page prints
  `Wartość produktów + Dostawa` one grosz away from `Razem`.
- **RULE-8 Every line answers its price and its state; zero is an amount, never an absence.** A line whose price did not move
  carries the handover's `currentPrice` unchanged (basket 03 RULE-8), and the *state* beside it says what that answer means: the
  price held (`repriced` at the same amount), nothing could be read (`stale`), or the offer is not for sale (`unavailable`). A
  line's movement is read off `handoverPrice` against `currentPrice`, never off a per-line difference: this element answers the
  checkout's three differences and no fourth (element 03 RULE-5). A `stale` or `unavailable` line therefore never withholds the
  answer: the three differences are still computed over the rows that answered, and `blocked` is a **separate** output naming the
  rows whose order line cannot be composed (RULE-3, RULE-4). `blocked: true` describes the order, never the calculation — a
  blocked checkout still answers every difference it can, which is what lets element 01 show what is left.
- **RULE-9 Repricing never touches the recipient or the delivery choice.** A newer handover re-prices the same checkout and the
  recipient is kept (**D24**); the choice is re-validated by element 09, never by this element.

## Open questions

| ID | Question | Recommendation |
|---|---|---|
| Q-08-1 (**closed — D32**) | the capture shows a delivery strike `10,49 → 0,00` labelled `SMART` and `oszczędzasz 10,49`; **D5** removed discounts and Smart! Monety from this increment, so nothing here produces that strike | **Closed by D32: the strike is a configured catalogue amount, not a computed one, so this element answers no strike at all.** A delivery method carries **two** configured amounts — `listPrice`, which the page strikes out, and `price`, which is charged — the strike renders `listPrice` where it is configured, the charge renders `price`, and a method without `listPrice` renders no strike (element 04 RULE-2). Their difference is the page's `oszczędzasz` (`10,49 − 0,00 = 10,49`) and is display arithmetic; only `price` reaches `delivery` here, through the `chosen-method` variant, and only the three differences below move. RP-4 is still the row that proves the numbers reconcile (`162,92` products, `0,00` delivery, `162,92` total) without inventing a discount, and element 01 VIEW-6/VIEW-10 render the pair from the catalogue |
| Q-08-2 (**closed**) | is the payment confirmation's `amount` compared to `totalWithDelivery` exactly, or with a tolerance? D22 says "compared" and names no tolerance | **Exact equality in fine units — same currency, no tolerance, no rounding at the comparison** (**D28**). `amount` is compared with `repricedTotals.totalWithDelivery` as the `long` tenths of a grosz both carry (`Money.java:36`), so the comparison never touches a rounded or a minor-unit value; a provider answering in minor units is converted once, in element 07's adapter, before it arrives (§Formula, "Units, precision, rounding"; RULE-7). Any tolerance is a fudge factor with no source, and an amount that does not match is the one thing a payment confirmation must catch |

## Recommendations

1. **Compute the difference from the handover's own totals, not from the lines' sum** — `difference.totalWithDelivery` is
   `totalWithDelivery − handover.totals.totalWithDelivery` (`Handover.java:113`), so a handover whose totals disagree with its lines is
   caught by the divergence this identity produces, not hidden by re-summing.
2. **Make `blocked` carry the offer ids.** RP-5 and RP-6 are the branches that stop the order, and the screen has to name the
   row that stopped it; a bare boolean forces a second read.
3. **Test RP-5 and RP-3 as one pair** — the identical numbers under a different line state is the cheapest proof that a
   `stale` line contributes nothing rather than contributing wrongly.
