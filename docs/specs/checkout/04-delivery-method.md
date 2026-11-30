# 04 — DeliveryMethod

**Role:** **Editor** — the *living configuration* flavour. The configured catalogue of delivery methods: always readable, no
draft, no freeze, no version. Its current state **is** the authoritative state, so a changed price or a disabled method is
in effect for the next read and nothing has to be published (D3).

**Provenance:** delivery is a configured method list plus a policy, and no carrier or pickup-point integration exists in this
increment (**D3**); the board's lane shows a chosen delivery with a point but no method catalogue
(`checkout.json checkout.delivery.chosen`); "delivery methods may depend … on content of the basket" `[SRT 78]`, "if you want
to deliver it to the Paczkomat, it will not work if you have wash machine … because it basically will not fit" `[SRT 79]`.
The two shapes the choice must finally fit are fulfilment's `Delivery(methodCode, location)`
(`services/fulfillment/src/main/java/shop/fulfillment/kernel/Delivery.java:8`) and
`DeliveryLocation(kind, pointId, address)` (`.../DeliveryLocation.java:13`).

**Definition:** one entry a customer may choose from, and everything a choice and a feasibility decision need: an opaque
`code`, the display `name`, whether the method delivers to a **point** or to an **address**, its **two configured amounts** —
`listPrice`, the amount the page strikes out, and `price`, the amount it charges (configuration, never a computation; **D32**) —
the promise wording shown beside it, and the **eligibility inputs** element 09 may read — declared, empty today
(Q10). The catalogue never holds a choice: exactly one method is chosen per checkout and that choice lives in `CheckoutProcess`
(D21, element 03; **RULE-11**).

## Fields

| Field | Type | Rule |
|---|---|---|
| `code` | opaque string, stable | RULE-1 — the identity fulfilment receives as `delivery.methodCode` |
| `name` | display text | the capture's "Allegro Delivery" (`checkout.json checkout.delivery.chosen.method`) |
| `kind` | `point` \| `address` | decides which location part is required; maps to fulfilment's `LocationKind.PICKUP_POINT` / `ADDRESS` (`.../LocationKind.java:6`) — RULE-3 |
| `price` | `Money` (`services/shopping/src/main/java/shop/shopping/kernel/Money.java:36`) | configuration only — the amount **charged**; RULE-2 |
| `listPrice` | `Money` or `null` | configuration only — the amount the page **strikes out** beside `price`; absent means the row renders no strike and enters no total — RULE-2, **D32** |
| `enabled` | boolean switch | a switched-off entry is not offered and cannot be chosen — RULE-7 |
| `promise` | display text | configured wording; the authoritative delivery range is the handover's `deliveryEstimate` — RULE-6 |
| `eligibility` | the content facts this entry may be judged on | **`[]` for every entry today** — RULE-5; Q10, which is element 09's Q9.1 |

A **point** method requires a `pointId` and forbids an address; an **address** method requires an `Address` and forbids a
point — the split fulfilment refuses otherwise (`.../DeliveryLocation.java:13-22`, `.../Address.java:8`).

**One shape with element 09.** The policy's request reads the same entry under its own names — `methodCode` for `code`, `place`
for `kind`, plus `enabled` and this entry's own `eligibility.content` (`docs/specs/checkout/09-delivery-methods-policy.md`
§Interface, its `Method`). One entry, two vocabularies; the translation is a field name at one boundary. `name` and `price` do
**not** travel in that request — the policy judges no display text and carries no `Money`: element 11 builds `deliveryOptions[]`
from this catalogue's `name`, `price` and `listPrice` beside element 09's verdicts (09 §Interface, its last bullet; D32). The
content facts are the entry's own declaration, read by that policy and empty today (Q10); the *content lines* are the handover's
lines minus their three amounts.

## Instance A — the capture's method, a pickup point

```yaml
- code: "ALLEGRO_ONE_BOX"
  name: "Allegro Delivery"                        # checkout.json checkout.delivery.chosen.method
  kind: point
  enabled: true
  price: { amount: 0, currency: PLN }             # 0,00 zł charged — SMART zeroes this row only; checkout.json checkout.delivery.chosen.smartPrice
  listPrice: { amount: 10490, currency: PLN }     # 10,49 zł struck out beside it; checkout.json checkout.delivery.chosen.price (D32)
  promise: "dostawa jutro – kup do 17:50"         # checkout.json checkout.delivery.chosen.promise, verbatim
  eligibility:
    content: []                                   # nothing is declared today — Q10 = element 09's Q9.1
```

The capture's point display (`pointName` "Allegro One Box", `pointAddress` "Żwirki i Wigury 11", `distance` "54 m od adresu",
`openingHours` "całodobowo", `pointDescription`) is **not** an attribute of the method: each such value needs a pickup-point
source, and D3 excludes that integration. Only the chosen `pointId` survives into the order (RULE-3).

## Instance B — an address method, no content restriction

```yaml
- code: "COURIER"                                 # the address method; the code fulfilment's own examples use
  name: "Kurier"
  kind: address
  enabled: true
  price: { amount: 14990, currency: PLN }         # 14,99 zł charged — no strike, no SMART: the capture discounts the One Box row only
  listPrice: null                                 # no strike on this row, so no configured list price (D32, RULE-2)
  promise: "dostawa 1–2 dni robocze"              # configured wording; no material carries it
  eligibility:
    content: []                                   # same: no entry declares a content fact today — Q10
```

**Two codes ship; two more are fixture-only.** The shipped catalogue holds exactly two entries — `ALLEGRO_ONE_BOX` (`point`,
charged `0,00 zł`) and `COURIER` (`address`, `14,99 zł`) — and every element names one of these two as a *configured* method.
`COURIER`'s code is the one fulfilment's order examples already use (`docs/specs/fulfillment/01-order.md` §Example instances); its `name`, `price` and `promise` are
configuration this spec does not source, and that is the point: **no material carries a delivery method list or a delivery
price rule** (`index.md` §Input materials row 14). Both entries are therefore the shape the catalogue must hold, not a claim
about a real tariff, and the captured strike `10,49 zł → 0,00 zł (SMART)` on the **One Box row only** is that entry's own
`listPrice` struck beside its charged `price` (D32, RULE-2): `COURIER` carries no `listPrice`, renders no strike and is charged
its full `14,99 zł`.

Two further entries are **fixture-only**, because the prototype's open list (`checkout-delivery-options--default`, D19 #1–#2)
renders four rows and element 01 VIEW-7 greys one of them:

```yaml
# fixture-only — read by the prototype and by element 09's I9; no deployment configures them
- code: "PUNKT_ODBIORU"
  name: "Punkt odbioru"                           # D19 #1
  kind: point
  enabled: true
  price: { amount: 0, currency: PLN }             # charged 0,00 zł — the configured amount, never a strike (RULE-2)
  listPrice: null                                 # a fixture row carries no strike either (D32)
  promise: "dostawa jutro – kup do 17:50"         # same configured wording as Instance A
  eligibility:
    content: []
- code: "AUTOMAT_PACZKOWY"
  name: "Automat paczkowy"                        # D19 #1 — the row D19 #2 greys
  kind: point
  enabled: true
  price: { amount: 0, currency: PLN }             # charged 0,00 zł, as above — no badge and no strike
  listPrice: null                                 # as above (D32)
  promise: "dostawa jutro – kup do 17:50"
  eligibility:
    content: []                                   # excluded by element 09's fixture entry (I9), never by a content fact
```

They differ from the shipped pair in their provenance and in one price: same shape, same `content: []`, same `listPrice: null`,
both point methods charged the configured `0,00 zł`, while the shipped pair is `0,00 zł` and `14,99 zł`. Any
further code enters the same way, declared here first; no element invents one of its own.

## Eligibility inputs — the content facts a rule could read (Q10 = element 09's Q9.1)

| Input | Available | Source |
|---|---|---|
| `quantity` per line | yes | `services/shopping/src/main/java/shop/shopping/kernel/Handover.java:82` |
| `lineCount` | yes — derived, `selection.size()`, not carried | `Handover.java:51` |
| `availability` per line | yes, but a blocking row never reaches checkout | `Handover.java:82`; basket HAND-1 |
| `seller` / `sellerCount` | yes — and irrelevant, one delivery covers the whole checkout | `Handover.java:82`; D21 |
| product **size**, **weight**, **category** | **no** — nothing in the handover or the offer snapshot carries one | Q10; `Handover.java:82` has `offerId/seller/quantity/availability/prices`, the snapshot `seller/title/picture/price` |
| pickup-point capacity or dimensions | **no** | D3 |

The transcript's own example `[SRT 79]` — a washing machine does not fit a pickup point — is decided on **size**, and no
source carries size. Every threshold is therefore unconfigured and **no entry declares a content fact**, which is why both
instances above declare `content: []` and every method is feasible for every content until Q10 is answered.

`Q10` here and `Q9.1` in element 09 are **one question with two ids**: no material carries size, weight or category, so a
point method cannot be judged against a large product. Element 09 owns the decision and its fixture carries the reserved
`CONTENT_NOT_ELIGIBLE` verdict; this catalogue owns only the declaration, which stays empty. Element 09's recommendation for
answering it — one eligibility attribute per **offer** (`deliveryPlaces`), carried as another `Line` component and moving the
digest to `v4` — is also the answer this element expects, because the fact belongs to the product, not to the method.

## Behaviour

| Operation | Precondition | Effect |
|---|---|---|
| `Methods()` | — | the enabled entries, in configured order — the list behind `POKAŻ WIĘCEJ METOD DOSTAW` (`checkout.json checkout.delivery.moreMethodsControl`) |
| `Method(code)` | `code` is configured | that entry; an unknown code is refused — RULE-7 |
| `ChooseDelivery(methodCode, location)` — element 03's operation, listed for the effect on this entry | the code resolves, the content is feasible (element 09), the location matches `kind` | the choice with **this** entry's `price`; it replaces the handover's `totals.delivery` (D16, element 08) |
| `Revalidate(choice, content)` | a newer handover arrived | feasible ⇒ choice kept; infeasible ⇒ cleared (D24, element 03) |

A choice is `{ code, pointId | address, price }` and it is **one per checkout** (**RULE-11**, D21).

## Domain rules

- **RULE-1 Codes are opaque and stable.** `ALLEGRO_ONE_BOX` is an identifier, never a name, a carrier or a parsed structure;
  it is what fulfilment stores as `delivery.methodCode` (`.../Delivery.java:8`) and labels nothing. Renaming the display
  `name` never changes a code; a code once retired is never reused for another method.
- **RULE-2 An entry carries two configured amounts, and neither is computed here.** `price` is what the checkout **charges**, and
  `listPrice` is what the page **strikes out** beside it (**D32**): the strike renders `listPrice` where it is configured, the
  charge renders `price` always, and a method without `listPrice` (`COURIER`, both fixture rows) renders **no strike** — never a
  strike of `price` against itself, never a derived, per-customer or SMART-computed figure. No rate table, no distance, no
  weight, no cart threshold, and no discount rule: the entry states both `Money` values and the checkout charges exactly `price`
  (D3, and D16 for how it enters the total). `0,00 zł` is a valid configured price — an amount, never "unknown"
  (`Money.java:36`, basket 03 RULE-8). Only `price` reaches `repricedTotals.delivery` and `difference.delivery` (element 08)
  and the order carries neither (RULE-8); `listPrice` is display configuration, so the page's `oszczędzasz` is `listPrice −
  price` on the row that has both (`10,49 − 0,00 = 10,49`, element 01 VIEW-10) and a `listPrice` below `price` is a
  configuration defect no rule here repairs.
- **RULE-3 `kind` decides the location.** A `point` method cannot be chosen without a `pointId`, an `address` method cannot be
  chosen without a complete `Address`; neither carries the other part. This is fulfilment's own invariant
  (`.../DeliveryLocation.java:13-22`) checked before the order is composed, so the refusal reaches the customer instead of a
  `422 ORDER_INCOMPLETE`. **The translation happens once, at the choice:** a `point` entry's choice is expressed, stored and
  composed as fulfilment's `PICKUP_POINT`, an `address` entry's as `ADDRESS` (`.../LocationKind.java:6`;
  `11-checkout-http-api.md:127` writes the choice in that spelling, its `location.kind` row at `:133`), so the aggregate's `delivery.location.kind`
  (`03-checkout-process.md:76`), the guard's state (element 10 §Interface, its `delivery ONE_BOX`) and the order
  (`06-order.md:97`) all carry fulfilment's spelling, while `point`/`address` stay this catalogue's own field
  (`11-checkout-http-api.md:72-87`, `deliveryOptions[]`) and element 09's `place` (`09-delivery-methods-policy.md:29`). No element
  translates a kind a second time.
- **RULE-4 The point id is opaque and is never resolved.** No carrier lookup, no opening hours, no distance, no address
  geocoding — D3 excludes the integration that would produce any of them.
- **RULE-5 Eligibility is declared, decided elsewhere.** The entry lists the content facts element 09 may read (`[SRT 78]`
  "delivery methods may depend … on content of the basket", `[SRT 88]` "you pick delivery method which is feasible for that
  content"); it never holds a verdict. Two checkouts with the same content and the same configuration therefore get the same
  feasible set — the decision is reproducible, not remembered.
- **RULE-6 The promise is wording, not a computation.** It is static configured text; the delivery range the customer is owed
  is the handover's `deliveryEstimate`, which the basket computed (basket element 05, its D24 day range and its D36/D43
  `today + 2 … today + 4`) and which the client never sees. A promise
  more precise than that range is deferred (`index.md` §Scope).
- **RULE-7 An unknown or switched-off code is refused.** The catalogue is the only authority: a choice naming a code that is
  not configured — retired after the page rendered, or never there — or one that is configured with `enabled: false`, is
  refused as a value the client supplied and the customer re-reads the list. It is never silently mapped to a default, and
  element 09 answers it with the same code it answers an unknown one, `METHOD_UNKNOWN` — one code per situation, never a
  second `*_DISABLED` state to render.
- **RULE-8 The method carries no money into the order.** Its price moves the checkout total (element 08) and stops there:
  fulfilment's `Delivery` holds `methodCode` and `location` only (`.../Delivery.java:8`) and fulfilment stores no money
  (fulfilment D5).
- **RULE-9 Living configuration, no versioning and no freeze.** A price or name change is effective on the next read; no
  version number is stored, no snapshot is frozen, and a past order is untouched by a later change because it never carried
  the price at all (RULE-8). This is the *living configuration* flavour: the current state is the authoritative state and
  there is no freeze step (D3; `index.md` §Scope lists no versioning of the catalogue). History is the configuration's own
  concern, not this slice's.
- **RULE-10 No method is chosen automatically.** The catalogue never pre-selects an entry: the capture shows a chosen delivery
  because the customer had already chosen it (`checkout.json derivedChecks.ambiguities`), not because the page decided.
- **RULE-11 Exactly one choice per checkout.** The checkout carries a single `delivery` — method code, location and price — for
  the whole handover content, never one per shipment, seller or parcel (**D21**). The handover's `selection[]` is never split
  for delivery (`Handover.java:82`), the policy (element 09) is asked about the whole content and one method, and
  `CheckoutProcess` holds one `delivery` field (`docs/specs/checkout/03-checkout-process.md`).

## State diff — the catalogue is edited in place

```diff
- price: { amount: 14990, currency: PLN }         # 14,99 zł — the courier
+ price: { amount: 13990, currency: PLN }         # 13,99 zł — effective on the next read (RULE-9)
  listPrice: null                                 # unchanged: this entry still carries no strike (RULE-2, D32)
```

No version, no `publishedAt`, no successor row: a checkouts-in-progress that re-prices (element 08) picks up the new amount,
and every order already placed keeps none of it (RULE-8).

## Domain events

None. A configuration change is not a checkout event — this catalogue is not part of the `checkout process` lane
(`board.excalidraw`, lane `checkout process`), and no material names a delivery-method event.

## Open questions

| ID | Question | Recommendation |
|---|---|---|
| Q10 **open** — carried from `log.md`, and the same question as element 09's `Q9.1` | what does the policy decide on? No material carries a product's size, weight or category, so `[SRT 79]`'s washing machine cannot be decided | **Ship the catalogue with `content: []` for every method and let element 09 answer `feasible` for all content** until a product dimension exists. It is the honest reading of a source that never supplies one, it keeps the whole guarded action (`[SRT 86-91]`) working, and it fails in the safe direction: the customer may choose a pickup point for a large item, which is a logistics problem, not a refused purchase. Answering Q10 means adding **one** content fact (the handover gains it, or a catalog read grows a dimension field) and configuring a threshold per method — this element's shape does not change |
| Q-04-2 | the capture's `promise` "dostawa jutro – kup do 17:50" is a carrier cut-off the customer reads as a commitment; no cut-off exists in this increment | **Keep `promise` as configured wording and never derive it from `deliveryEstimate`**, which the client never sees (RULE-6); element 01 renders the configured text only. A promised date needs the carrier source D3 excludes |

## Recommendations

1. **Keep the catalogue out of the aggregate** — it is read-only configuration behind one port, the basket's `FixtureOfferCatalog`
   pattern (basket element 08), so element 09 and element 10 can be tested by swapping a list, not a database.
2. **Refuse a mismatched location before composing the order** (RULE-3): fulfilment would answer `422 ORDER_INCOMPLETE` naming
   `delivery.location.pointId`, but by then the customer's payment confirmation has already happened.
3. **Never put a threshold in this element** — Q10 is the one place the transcript's example cannot be honoured, and a made-up
   kilogram limit would read as a business rule no one owns.
