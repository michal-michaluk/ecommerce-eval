# 10 — CheckoutGuard (decision — the terminal action)

**Role:** **Automated decision** — the gate in front of the order. It reads the checkout's state and answers `allowed`, or
`refused` with an **ordered list of reason codes** that element 01 renders and element 11 puts on the wire. Nothing is
composed, `placedAt` is not minted and nothing is posted to fulfilment unless this decision answers `allowed`; a refusal
leaves the checkout `open` and the basket untouched.

**Provenance:** `SRT 85` "terminal action to basically process the checkout"; `SRT 86` "it is guarded action as well";
`SRT 87` "we need to have all that matching"; `SRT 88` "you pick delivery method which is feasible for that content of
the order of the basket"; `SRT 89` "we have all the data needed for processing"; `SRT 90` "we have an obligation as a
company to deliver those goods to you"; `SRT 91` "it is important that we validate everything". Board lane
`checkout process`: the read model `checkout` and no crossing before `ordered`
(`docs/raw/ecommerce-eventstorming.jpg`). Binding decisions: **D13** (the crossing is ours), **D15**/**D22** (payment is a
confirmation of id, method, amount), **D21** (one delivery per checkout), **D24** (the choice is re-validated), **D12**
(invoicing captured and carried), **D14** (recipient owned by checkout). Wire vocabulary: element 11 §Guard reason codes
(`11-checkout-http-api.md`) — **this decision decides, that table spells**. Prototype `checkout-blocked--default` renders
three of the five refusals (D19 #9–#13).

## Interface

```text
CheckoutGuard.decide(state) → GuardVerdict

state = { lines:      [ RepricedLine ],                     # element 08's output, element 14's details
          delivery:   { methodCode, location } | none,      # one choice per checkout (D21)
          feasibility:[ { methodCode, feasible, reason } ], # element 09's answer for this very content
          recipient:  { name, street, postalCode, city, country, phone } | none,
          invoicing:  { needed, buyerName, nip } }

RepricedLine = { offerId,
                 productNumber | none,                      # absent when element 14's read failed (14 §Port)
                 name          | none,                      # same
                 state: repriced | stale | unavailable }    # element 08 B-1…B-4

GuardVerdict = allowed
             | refused(reasons: [ ReasonCode… ],            # ordered, no duplicates, never empty
                       missing: [ String… ])               # payload paths of the absent components; [] when none
```

- **One row per re-priced line, not per handover row**: `productNumber`, `name` and the blocking `state` are facts the
  handover does not carry (`Handover.java:82-105` carries `offerId/seller/quantity/availability/prices`), so the guard reads
  element 08's output and element 14's details — `repricedTotals` is what the guard and the confirmation see, never
  `handoverTotals` (element 03 RULE-5).
- `allowed` carries nothing: no "allowed but", no warning channel — a notice is the view's.
- `refused` carries **codes and component paths, never sentences**: `reasons[]` is the ordered code list, and `missing[]` names
  what is absent behind C3 and C4 as payload paths — `recipient`, `recipient.phone`, `recipient.address.postalCode`,
  `invoice.buyerName`, `invoice.nip` — mirroring fulfilment's `ORDER_INCOMPLETE missing[]` (**D37**). Element 01 owns the sentence,
  and the per-row reason a greyed delivery option shows comes from `deliveryOptions[].reason` (element 11 §1), never from a guard
  detail.
- `missing[]` is a list of strings and nothing else: one entry per absent component, in the payload's own field order, the
  whole-block form (`recipient`) when the block itself is absent, and `[]` when only C1, C2 or C5 refused — those three name no
  component, because there is no field to point at (the delivery is a choice, not a value; an unread offer is named by element
  08's `blocked` ids). C3 and C4 are the only conditions a component list describes, and the array never duplicates a code: the
  code says *which condition*, the array says *which field* (element 11 §Guard reason codes).
- **No payment field and no total.** The confirmation is obtained at a later step of the same transaction (element 11 §4
  steps 4 → 5, element 07 RULE-5), so a state read by this decision always has `payment: none`; a condition on it could
  never be satisfied on the read path (element 11 §1 computes `guard` on every `GET`). The amount equality of **D22** is
  enforced by the confirmation step, not here — see §Not conditions.
- **Precondition:** `feasibility` is element 09's verdict list for *this* content. The guard cannot detect a list computed
  for another revision; element 03's re-validation (**D24**) is what keeps it true, which is why a new handover clears an
  infeasible choice instead of reaching this decision.
- **Precondition:** the guard is consulted only in state `open`, and only before the payment confirmation — a first
  attempt at `Confirm()` reaches it as step 4 of element 11 §4, before the freeze. In `confirmed` the order is frozen and
  the call to fulfilment may be retried: a **concurrent** confirm answers `409 CONCURRENT_MODIFICATION` (the row's
  optimistic lock, basket D62), a **later** confirm replays steps 6–7 and re-sends the frozen order (element 11 §4), and
  neither reaches the guard. In `ordered` a repeat answers the receipt already given (`200` + `duplicate: true`,
  element 11 §4). The states are `open → confirmed → ordered` (**D25**, element 03 RULE-13), with the one back-edge
`confirmed → open` that a definite fulfilment refusal performs (**D38**) — never a handover, which is refused here as
`CHECKOUT_FROZEN`.

## Decision — the five conditions

| Rule | Condition | Applicable when | Satisfied when | Reason code when unmet |
|---|---|---|---|---|
| **C1** | delivery chosen | always | `delivery ≠ none` | `DELIVERY_NOT_CHOSEN` |
| **C2** | delivery feasible | `delivery ≠ none` | element 09 answers `feasible: true` for `delivery.methodCode` | `DELIVERY_METHOD_NOT_FEASIBLE` |
| **C3** | recipient complete | always | `recipient ≠ none` with `name`, `street`, `postalCode`, `city`, `country`, `phone` all non-blank | `RECIPIENT_MISSING` |
| **C4** | invoicing complete | always | `needed = false`, or `needed = true` with `buyerName` and `nip` both non-blank | `INVOICING_DATA_INCOMPLETE` |
| **C5** | every line is orderable | always | every `RepricedLine` has a non-blank `productNumber` and `name`, and `state ≠ unavailable` | `OFFER_DETAILS_MISSING` |

**Applicability is part of the decision, not an optimisation.** C2 has exactly one dependency: with no choice there is no
method to judge, so C1 alone answers and C2 is not applicable (`G2`). Without that rule the table would have to answer a
feasibility question about `none` — an undefined input. Every other condition is applied on every state, never
short-circuited (`G12`, `G13`): the refusal lists every unmet condition, so the customer does not fix one thing per
attempt. Stated as a rule: *within the applicable set there is no early exit; outside it a condition is not evaluated at
all*.

Where each condition comes from:

- **C1** — D21 (one delivery per checkout), element 04 RULE-10 ("no method is chosen automatically"), `SRT 88`; the
  capture shows `delivery null` as `nie wybrano metody dostawy` (D19 #12, element 01 VIEW-8).
- **C2** — `SRT 88` "delivery method which is feasible for that content"; element 09 is the decision, and element 04 RULE-5
  forbids the catalogue from holding a verdict. Reachable as D24's re-validation case; unreachable with the shipped
  catalogue, which declares no content restriction (element 04 §Q10, element 11 §Guard reason codes).
- **C3** — D14 (recipient owned by checkout) and element 05 RULE-2/RULE-3 (name, the four address components and the phone
  each non-blank; no format check on the phone). The four address components are exactly what fulfilment's `Address`
  refuses without (`services/fulfillment/src/main/java/shop/fulfillment/kernel/Address.java:8`); `name` and `phone` are the
  capture's `Odbiorca przesyłki` fields (`checkout.json` `checkout.recipient.name`, `.phone`), and `name` is the buyer name of
  a consumer order (element 05 RULE-5) — so it is a real requirement, not decoration. `missing[]` names which of those six is
  absent, in the payload's order (D37, §Reason codes).
- **C4** — D12 (captured and carried, no checksum, no VAT) and element 05 RULE-4/RULE-5: with `needed: false` the buyer name
  is the recipient's own name (non-blank by C3) and `nip` is `null`, so nothing is missing; with `needed: true` both company
  fields are required. This is the one shape that keeps `Invoicing.java:14-16` (non-blank `buyerName`) and
  `Invoicing.java:17-22` (`nip` optional, address required — the recipient's, always present) satisfiable by every allowed
  state. `missing[]` names the two company fields when they are the refused part (D37, §Reason codes).
- **C5** — element 08 RULE-3/B-4 (`unavailable` blocks the **order**, while the totals cover the rows that answered —
  element 08 RP-6) plus element 14 §Port (`productNumber` and `name` are optional and a
  failed read leaves them absent, "the confirm then refuses (`OFFER_DETAILS_MISSING`)"), plus element 06 RULE-4/RULE-6 (a
  line with a blank product number or name is one fulfilment refuses with `422 ORDER_INCOMPLETE`). One code for both halves
  because they are one cause: the catalogue did not answer about that line. A `removed` offer answers no snapshot, so it
  fails both halves at once, and a **failed** read is the same defect one branch earlier: element 08 B-2/RP-5 leaves the
  line `stale` **without** identifiers, so it is refused here too. Only a `stale` line from a read that did answer — B-3,
  a foreign-currency price — carries its `productNumber`/`name` and is composable (element 08 RULE-3).

## Reason codes — the wire vocabulary and its order

Element 11 §Guard reason codes fixes these five names and this order; the guard decides, the client branches on the
strings. `reasons[]` is an array of strings on the wire (element 11 §Guard reason codes), never objects.

| # | Code | C | What the customer must do | Accepted copy |
|---|---|---|---|---|
| 1 | `DELIVERY_NOT_CHOSEN` | C1 | choose a method | `wybierz metodę dostawy` (D19 #10, element 01 VIEW-8/VIEW-12) |
| 2 | `DELIVERY_METHOD_NOT_FEASIBLE` | C2 | choose another method, or a destination of the method's kind | none yet — Q10.1 |
| 3 | `RECIPIENT_MISSING` | C3 | complete the recipient — name, address, phone | `podaj numer telefonu` (D19 #10) when the phone is the missing part; the field line comes from the state (element 01 VIEW-3/VIEW-12). `missing[]` names the components (`recipient`, `recipient.phone`, `recipient.name`, `recipient.address.postalCode`, … — D37) |
| 4 | `INVOICING_DATA_INCOMPLETE` | C4 | give `NIP` and the company name, or untick the invoice | `uzupełnij NIP` (D19 #10); `missing[]` names the absent fields (`invoice.buyerName`, `invoice.nip` — D37) |
| 5 | `OFFER_DETAILS_MISSING` | C5 | retry once the catalogue answers; a removed offer cannot be ordered | none yet — Q10.1 |

- **The order is the contract**: it is the page's order and the wire's order at once, so a refusal renders and serialises
  identically on every call (G13, G14, G15).
- **One code per condition**, no code a superset of another: a list never needs de-duplication and never hides a fixable
  reason behind an unfixable one of the same family.
- **`RECIPIENT_MISSING` covers absence and incompleteness** — one code, because element 11 has one name for it (§Guard
  reason codes: "`recipient` is `null`, or a stored component is blank"). Which field is missing is `missing[]`'s job (**D37**),
  both on the wire and on the page: the page renders the stored recipient and its own state lines (element 01 VIEW-3/VIEW-12) and
  the wire names the same components as payload paths. The guard stays a decision and not a second validator of the fields element
  05 RULE-2 already enforces at the write route (element 11 §3 answers `400` for a blank component, so a stored recipient
  that reached the guard is normally complete already — C3 then fails only for a checkout whose recipient was never saved).
- Codes 2 and 5 have **no accepted copy** in D19, which numbered only the three the prototype renders (element 01 Q-01-3): Q10.1.

## Rules — what the guard is and is not

1. **It never mutates state.** No write, no event, no fulfilment call, no basket operation, no clock read, no I/O. It is a
   pure function of `state`; element 03 performs the transition after an `allowed` answer (element 03 RULE-9/RULE-13).
2. **It is the only gate over the checkout state**, and one of two ordered gates in `Confirm()`: the confirmation (element
   07, D15) is the other, and element 11 §4 runs steps 3 → 4 → 5 → 6 in one transaction, so no order is composed, hashed or
   posted until all three of the re-pricing, this decision and the confirmation have passed (element 03 RULE-9, `SRT 86-91`).
   The guard is not a substitute for the confirmation and never inspects it.
3. **The same state always yields the same verdict** — same codes, same order, no timestamps, no randomness (G14).
4. **A refusal leaves the checkout `open` and the basket untouched** — nothing is archived, nothing is cleared, no
   `orderHash` and no `placedAt` are minted, and the recipient and delivery choice stay stored so the retry re-enters no data
   (element 11 §4, basket HAND-6, D14). The basket is archived only on `ordered`, through the `kernel` port (D23).
5. **A refusal is not an internal error.** No `ShoppingException.Error` is raised for it and no `5xx` answers it: element 11
   renders the verdict as `422 CHECKOUT_NOT_READY` with `reasons[]` and `missing[]` in the basket's own envelope (`BasketErrorAdvice`, D48).
   The guard itself is transport-free and knows no status.
6. **It validates, it never repairs** — no default method, no prefilled phone, no retried read, no re-priced line. A value
   the guard cannot accept is a refusal, not a correction.

## Not conditions — stated so they are not re-invented

| Input that looks like a condition | Why it is not this decision's |
|---|---|
| the payment confirmation (`id`, `method`, `amount`) | it is obtained **after** the guard, at element 11 §4 step 5 (element 07 RULE-5), and its three outcomes are answered there against `repricedTotals.totalWithDelivery` (**D22**) → `422 PAYMENT_AMOUNT_MISMATCH`, `422 PAYMENT_DECLINED`, `503 PAYMENT_UNAVAILABLE`. The guard sees `payment: none` on every read (element 11 §1 computes `guard` on `GET`), so a payment condition here would make `ready: true` unreachable and refuse every confirm. The obligation chain is kept by the transaction, not by one function |
| the re-pricing **difference** | a moved total is refused by element 11 §4 step 3 as `422 PRICE_CHANGED`, before the guard is asked (element 03 RULE-5). The guard never sees the difference; element 01 VIEW-11 keeps the action enabled on the render and the wire refuses at the confirm — two different moments, one rule (basket D31) |
| the total itself | it is element 08's output and element 07's comparison; the guard carries no `Money` (element 06 RULE-5) |
| stock / reservation | checkout reserves nothing and the estimate arrived in the handover (index §Properties, basket D33) |
| the basket's later clearing | a consequence of `ordered`, not a condition (D23) |
| the invoice flag alone | only its data is a condition; `needed: false` makes C4 vacuous (D12, element 05 RULE-5) |
| the checkout's `state` | a precondition (§Interface), never a reason code. Element 11 §4 step 1 routes it before any step this decision could answer — `open` runs the whole list, `confirmed` jumps to step 6, `ordered` answers `200` + `duplicate: true` (element 11 §4) — and that route's two `409`s are `HANDOVER_STALE` and `CONCURRENT_MODIFICATION`, never the state |

## Parameter and value-object origins

| Value object | Values | Origin | Source |
|---|---|---|---|
| `RepricedLine` | offerId, productNumber, name, state | Derived + Integration | element 08 (`08-checkout-repricing.md` §Inputs/Output), element 14 §Port |
| `delivery` | methodCode, location | Business concept | element 04's choice, held by element 03 (D21) |
| `feasibility` | methodCode, feasible, reason | Derived | element 09 (this very content) |
| `recipient` | name, street, postalCode, city, country, phone | Business concept | element 05, checkout-owned (D14) |
| `invoicing` | needed, buyerName, nip | Business concept | element 05 RULE-4/RULE-5 (D12) |
| `GuardVerdict`, codes, order | — | Derived | this element; the spellings are element 11's |

## Variants and configurations

**None, deliberately.** No material makes a guard condition configurable, and a configurable gate would let a deployment
drop the company's obligation (`SRT 90`) by editing a key. The only configuration the guard reads is indirect — the method
catalogue, through element 09's verdict. There is therefore no selector, no fallback and no variant row: the five-condition
table is the whole logic.

## Scenarios

Legend — `lines ok` = two `RepricedLine`s, `OF-1001`/`OF-1002`, both `repriced`, `productNumber` `75423`/`75375`, `name` set.
`one line no name` = the same with `OF-1002.name` absent. `one line gone` = `OF-1002` with `state: unavailable` and no
`productNumber`/`name` (element 14 answers `removed`). `one line stale` = `OF-1002` `state: stale` with its details present —
element 08 B-3, the one `stale` branch where the read answered (a failed read, B-2, leaves no `productNumber`/`name`).
`delivery ONE_BOX` = `{methodCode "ALLEGRO_ONE_BOX", location {kind: PICKUP_POINT, pointId "POINT-WRO-001"}}` — the kind here is
the **stored** one, fulfilment's `PICKUP_POINT`/`ADDRESS`, because the state is read from the aggregate (`03-checkout-process.md:76`)
where element 04 RULE-3 mapped the catalogue's `point`/`address` once, at the choice; the guard never sees the catalogue spelling
and performs no translation of its own.
`feasible` / `infeasible` = element 09's answer for that code. `recipient full` = `{name "Michał Michaluk", street "Żwirki i
Wigury 7/9", postalCode "54-621", city "Wrocław", country "PL", phone "+48504773082"}`; `no phone` = the same with `phone`
blank; `—` = no recipient stored. `invoicing off` = `{needed: false}`, both company fields absent (element 05 RULE-4); `invoice no nip` = `{needed: true,
buyerName: none, nip: none}` (the prototype's `brak NIP-u i nazwy firmy`); `invoice ok` = `{needed: true, buyerName
"Bottega sp. z o.o.", nip "8992740123"}`.

| # | lines | delivery | feasibility | recipient | invoicing | expected |
|---|---|---|---|---|---|---|
| G1 | ok | `ONE_BOX` | feasible | full | off | **allowed** |
| G2 | ok | — | feasible list, no choice | full | off | **refused** `[DELIVERY_NOT_CHOSEN]` — C2 is not applicable |
| G3 | ok | `ONE_BOX` | feasible | full | invoice ok | **allowed** — the invoice branch adds requirements, it does not move the price (D12, element 06 RULE-5) |
| G4 | ok | `ONE_BOX` | infeasible (`CONTENT_NOT_ELIGIBLE`) | full | off | **refused** `[DELIVERY_METHOD_NOT_FEASIBLE]` — the code names the fact, not element 09's reason |
| G5 | ok | `ONE_BOX` | feasible | — | off | **refused** `[RECIPIENT_MISSING]` with `missing: ["recipient"]` |
| G6 | ok | `ONE_BOX` | feasible | no phone | off | **refused** `[RECIPIENT_MISSING]` with `missing: ["recipient.phone"]` — one code for absence and incompleteness, the field is `missing[]`'s job (D37) |
| G7 | ok | `ONE_BOX` | feasible | full | invoice no nip | **refused** `[INVOICING_DATA_INCOMPLETE]` with `missing: ["invoice.buyerName", "invoice.nip"]` |
| G8 | ok | `ONE_BOX` | feasible | full | invoicing off | **allowed** — a consumer order: the buyer name is the recipient's own, `nip` is `null` (element 05 RULE-4/RULE-5) |
| G9 | one line no name | `ONE_BOX` | feasible | full | off | **refused** `[OFFER_DETAILS_MISSING]` — fulfilment would answer `422 ORDER_INCOMPLETE` with `lines.name` (element 06 RULE-6) |
| G10 | one line gone | `ONE_BOX` | feasible | full | off | **refused** `[OFFER_DETAILS_MISSING]` — element 08 B-4/RP-6: `unavailable` blocks the **order** while the totals cover the rows that answered, and the cause is the missing details |
| G11 | one line stale | `ONE_BOX` | feasible | full | off | **allowed** — a `stale` line **whose details are present** is not blocking: that is element 08 B-3, a foreign-currency answer where the read did answer, so `productNumber`/`name` are there (element 08 RULE-3). A `stale` line from a **failed** read is B-2/RP-5: no identifiers came with it, so C5 refuses `OFFER_DETAILS_MISSING` |
| G12 | one line no name | — | feasible list, no choice | — | invoice no nip | **refused** `[DELIVERY_NOT_CHOSEN, RECIPIENT_MISSING, INVOICING_DATA_INCOMPLETE, OFFER_DETAILS_MISSING]` with `missing: ["recipient", "invoice.buyerName", "invoice.nip"]` — every applicable condition, in wire order, once each, and the component list in payload order |
| G13 | ok | — | feasible list, no choice | no phone | invoice no nip | **refused** `[DELIVERY_NOT_CHOSEN, RECIPIENT_MISSING, INVOICING_DATA_INCOMPLETE]` with `missing: ["recipient.phone", "invoice.buyerName", "invoice.nip"]` — the prototype's blocked state (`checkout-blocked--default`, D19 #9–#13) in its order, with the company name *and* the NIP both absent |
| G14 | ok | `ONE_BOX` | feasible | full | off | **allowed**, and a second `decide` on the same state answers `allowed` again — determinism, nothing consumed |
| G15 | one line no name | `ONE_BOX` | infeasible (`LOCATION_REQUIRED`) | full | off | **refused** `[DELIVERY_METHOD_NOT_FEASIBLE, OFFER_DETAILS_MISSING]` — page order, not evaluation order |
| G16 | ok | `ONE_BOX` | feasible | full | off | **allowed** although no payment confirmation exists anywhere in this state — the guard is never read with one (element 11 §4 steps 4 → 5) |

## Open questions

| ID | Question | Recommendation |
|---|---|---|
| Q10.1 | `DELIVERY_METHOD_NOT_FEASIBLE` and `OFFER_DETAILS_MISSING` have no accepted copy — D19 numbered only the three reasons the prototype renders, and element 01 Q-01-3 acknowledges the gap | Reuse element 01 VIEW-12's shape with **one reason on the section it belongs to** (`Dostawa`, `Podsumowanie`) and fix the wording together with element 04 and element 14; no new panel, and no string is invented before that |
| Q10.2 (**answered — D37**) | `RECIPIENT_MISSING` is one wire code for "no recipient" and "a component blank". Should the wire name the missing component, as element 11 §3 does for invoicing (`INVOICING_NIP_MISSING`)? | **D37: yes — the refusal carries a `missing[]` array beside the single code**, naming the absent components as payload paths (`recipient`, `recipient.phone`, `invoice.buyerName`, `invoice.nip`), mirroring fulfilment's `ORDER_INCOMPLETE missing[]`. The code stays one per condition and the array names the field; element 11 §3's write refusal gains the same `missing[]` beside its existing `INVOICING_NIP_MISSING` marker, so both paths name the field the same way |

## Recommendations

1. **Implement in wire order** (C1…C5) and build `reasons[]` by iterating that order: precedence then cannot drift from the
   table, and G12–G13 stay green without a second sorting rule.
2. **Build the guard before the order composition and the fulfilment client** — it is pure, needs no Spring, no clock and no
   network, and it is the only place the "no order before everything matches" property exists (`SRT 86-91`). G1–G16 are its
   table test.
3. **Keep the payment confirmation out of it** — the moment a confirmation becomes an input, `GET` can no longer answer
   `ready: true` (element 11 §1) and the endpoint's only useful read is lost. D15/D22 are satisfied by the ordered steps of
   one transaction (element 03 RULE-9).
4. **Refuse, never repair** (rule 6): a default method, a filled phone or a re-read price would each hide a state the
   customer has to see.
5. **Act on `DELIVERY_METHOD_NOT_FEASIBLE`** — it is the signal element 03 acts on when the content really excludes the
   choice: re-validate and clear it (D24), so the refusal is fixable on the page.
