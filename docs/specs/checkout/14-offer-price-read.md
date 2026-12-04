# 14 — Offer price read

**Role:** the port through which this slice learns what an offer costs **now**, what it is called and what product number it
carries — the input of element 08's re-pricing (D31, HAND-5) and of the order composition (element 12,
`services/fulfillment/src/main/java/shop/fulfillment/kernel/OrderLine.java:12-26`). Both are needs the handover cannot satisfy: it carries the basket's snapshot
(`services/shopping/src/main/java/shop/shopping/kernel/Handover.java:82-105`: `offerId`, `seller`, `quantity`, three amounts, availability) and neither a current price nor a
product number.

**It is this slice's own port, not the basket's.** The basket's `OfferCatalog` is package-private in `shop.shopping.basket`
(`basket/OfferCatalog.java:34`) and a slice may not name another slice's type — the compiler stops it before ArchUnit does
(`docs/arch/microservice-java-spring/code-structure.md:77-98`, `structure.slice-package-private`, `structure.slice-compiler-first`).
Two ports over one provider is the cost of the isolation; sharing the type would be the violation.

**The catalogue fact this element lives with.** There is **no** HTTP offer read to call: the routes are a specification
(`docs/specs/catalog/12-catalog-http-api.md:11-34`) and `services/catalog/src/main` holds no controller — its Java tree is
`AppRunner`, `AppConfiguration`, `tools/*` and empty `mediators/`. Prices reach consumers only as events —
`OfferPublished`, `PricesChanged`, `ProductRemoved` on `catalog.offer.events.v1`
(`docs/specs/catalog/13-shopping-events.md:36-66`) — and this slice subscribes to nothing in this increment (index.md §Current
code, row "Catalogue live price on demand"). So the increment ships the **port and the fixture adapter**, exactly as the basket
did for the same reason (basket 08 §Increments, D38).

**Spec artifact:** none on the wire. There is no endpoint to prove against, so a `prove` scenario would assert this spec's own
invention; the fixture below is the executable stand-in, and its behaviour is observable through element 11's `repricing` block.

## Port

```text
OfferSnapshotRead.read(List<OfferId>) → List<OfferSnapshot>      # one batched call per re-pricing

OfferSnapshot = { offerId,
                  productNumber,        # the catalogue's identifier — this port's name for it, mapped at the adapter (D39); absent when the read did not answer, and never invented when the provider answers without one
                  name,                 # the catalogue title, same
                  currentPrice: Money,  # the price the offer is sold at now, one unit; absent on a failed read (D52)
                  discount:      Money, # the flattened discount of kind discount, never a rule; absent on a failed read (D52)
                  availability:  Availability,   # kernel/Availability.java:23 — status + reason + stale
                  readAt:        Instant }  # one instant per read; absent on a failed read (D52)
```

- **One call per re-pricing, batched by offer id.** Two calls per confirm, never one per line: a page with twenty rows must not
  make twenty calls (basket 08 §Port makes the same ruling on the same provider).
- **A failed read states no amount and no instant.** `currentPrice`, `discount` and `readAt` are stated together or not at all
  (D52): a read that answered nothing has no price to state, and `Money.zero` would be a stated `0,00 zł`
  (`services/shopping/src/main/java/shop/shopping/kernel/Money.java`, RULE-8) — a price nobody read. The line's fallback is the
  handover's pair (element 08 B-2/RULE-3), never a number invented by this port, so the row reads `stale` off the absent
  `readAt` and the `unreadable` availability and not off a plausible-looking amount.
- **`readAt` is one instant per read**, sampled once for the whole batch (D52): it is element 03's `repricedAt` and the ordering
  of two observations, so two lines of one read may never look ordered against each other.
- **The answer holds one snapshot per offer the provider answered about.** An id the answer omits is answered as
  `removed` with `stale: false` — the provider answered and left the offer out, which is a fact, not a failure
  (basket 08 §Failure mapping, A3).
- **`Availability` is `kernel`'s own type** (`services/shopping/src/main/java/shop/shopping/kernel/Availability.java:23-38`): status, reason and `stale` are already fixed there,
  so this port adds no second availability vocabulary and the client renders one.
- **`productNumber` and `name` are optional on purpose.** A failed read leaves them absent, and the confirm then refuses with
  `OFFER_DETAILS_MISSING` (element 10 C5, element 11 §Guard reason codes) instead of posting a line fulfilment would answer
  `422 ORDER_INCOMPLETE` for (`services/fulfillment/src/main/java/shop/fulfillment/kernel/OrderLine.java:12-26`). The read path
  is unaffected: the page still renders, with the handover price and `stale`. That is the one place this port can block a sale,
  and it blocks it before an order exists.
- **A read that answered without a product number states none, and the line falls back to the offer's number** — that fallback is
  element 08's (§Output), never this port's: the port answers what the catalogue states, and element 04's
  `identity.product_number` is optional and is not derived from `offer_number` (browsing element 04 §Fields, correction C11). The
  port therefore has two absences to keep apart: *no answer* leaves `productNumber` absent and blocks (D52), while *an answer with
  no product number* forces no refusal — the line still composes, from the offer's number.

## Fields consumed — and nothing else

| Field | Used for | If absent |
|---|---|---|
| `offerId` | matching a snapshot to a handover row | no snapshot answers for it, which is `removed` → `unavailable` with `stale: false` (element 08 B-4/RULE-4) — a failed read answers every requested id (D52), so an absence is never a failure |
| `productNumber` | element 12's `lines[].productNumber`, and `lines[].productNumber` in the read view | the confirm refuses with `OFFER_DETAILS_MISSING`; the view omits the field. An answer that carries no product number is not this absence: element 08's line carries the offer's number instead (§Port, `08-checkout-repricing.md` §Output) |
| `name` | element 12's `lines[].name` | as above |
| `currentPrice` | element 08's re-pricing: the price now against the handover's | last known value; never recomputed from a discount rule (basket 08 D22/D40) |
| `discount` | element 08's discount line | last known value |
| `availability` | element 09's feasibility and element 10's guard | `unavailable` with reason `notRead` → `stale: true` (basket 08 A4; the two names `kernel/Availability.java:26-38` actually has) |
| `readAt` | element 03's `repricedAt`, and the ordering of two observations | the read is `stale: true` |

## Failure → the re-pricing rule

The rule is element 08's, restated here because it is the contract of this adapter:

| Provider outcome | Re-pricing | `difference` | Guard |
|---|---|---|---|
| `200` with the batch | handover price replaced by the snapshot, `stale: false` | computed (D31) | unchanged while every row answers `priced`; a row the batch itself carries as `removed` is the row below |
| `200` omitting an id | that row `removed` → `unavailable`, `blocked: true`, `stale: false` | computed from the rows that answered | **blocking, not unchanged**: the confirm refuses `OFFER_DETAILS_MISSING`, because an offer the read did not answer for has no `productNumber`/`name` (element 10 C5, element 08 B-4/RULE-4) |
| timeout, `5xx`, `401`/`403` | **the handover's price is kept**, the line `stale`, `readAt` absent | `direction: same`, `amount: 0` — a price that could not be read is never reported as a change | unchanged on read; the confirm refuses `OFFER_DETAILS_MISSING` because the refused read left `productNumber`/`name` absent |
| answer with another currency | that row keeps its handover price, `stale: true` — never a silent move into a foreign currency (basket 08 D63) | zero for that row | unchanged |

**Why `same` and not "unknown".** Element 08's `difference` carries a `direction` because an amount never goes negative
(`Money.java:48-52`), so "no movement" has one spelling: `direction: same`, `amount: 0` (element 03's own instance A). Reporting
an unread price as a change would refuse a sale the customer could complete, and reporting it as `same` while showing a stale price
would lie about which one is charged — so the line's own state carries the staleness and the difference stays `same`.

## Fixture adapter

**Retired.** `FixtureOfferSnapshotRead` and the `checkout.catalogue.*` block it read are gone (`583f724`): checkout reads through
the shared `OfferContentRead`, which `browsing`'s `ProviderOfferClient` implements over element 09's mock provider, so the seed
that answers this element's goldens is element 09's own
`docs/specs/browsing-delivery/prototypes/mock/seed.json` — element 04's object, money as element 04's PLN text (`99,89` is
`99890`, `money/Money.java` D34). A test states its own fakes instead of a seed constructor (`CheckoutApiFixture.Offers`, and the
answer fixtures of `CheckoutRepricingTest`), which supersedes D53's `Seed(offerId, productNumber, name, currentPrice, currency,
availability)` shape.

| Seed document | What it answers |
|---|---|
| `OF-1001` | `identity.product_number: "75423"`, title `LEGO Star Wars X-Wing`, `price.current: "99,89"`, `price.prior: "109,89"`, 9 units, seller `UGREEN_POLSKA`, warehouse `WAW-1`, `available` |
| `OF-1002` | `identity.product_number: "75375"`, title `LEGO Sokół Millennium`, `price.current: "64,99"`, `price.prior: "69,90"`, 9 units, the same seller and warehouse, `available` |
| an id the seed does not hold | `404 OFFER_NOT_FOUND` → this port's empty answer → the line is `removed` → `unavailable` (B-4) |
| the fault `browsing.provider.fault: unreadable` | the provider refuses every call → `OfferUnreadable.refused` → a failed read (B-2, RP-5): the handover's pair stands, `productNumber`/`name` absent, the order blocked |
| the fault `browsing.provider.fault: unavailable` | no answer at all → `OfferUnreadable.unanswered`, the same failed line |
| the fault `browsing.provider.fault: price-changed` | every offer answers `price.current: "101,89"` (`ProviderOfferClient.MOVED_PRICE`) — a re-read that moves the total, i.e. the input `422 PRICE_CHANGED` is decided on; the refusal itself is not asserted by `checkout-api.prove.md` (element 11 Q23) |

The two offers are the basket contract's own (`docs/specs/basket/prototypes/basket-api.prove.md` steps 3-4): the numbers are
the same, but they are **two seeds**, not one — the basket contract runs against its own ConfigMap fixture
(`services/shopping/k8s/base/configmap.yaml`, `docs/shopping`'s offer fixture) because that fixture answers a per-read stock queue
this element does not need, so a change to one price is a change to both documents or the two contracts disagree.

**A read states what the provider states, not only the money.** The three branches element 08 must decide beyond the happy path
are reachable as data: an answer in another currency (B-3, RP-7), an explicit `unavailable` content (B-4, RP-6) and an
`outOfStock` answer (element 09's feasibility, G-series) — as a fixture in `CheckoutRepricingTest` and, where element 09's object
can state it, as a document. `productNumber` and `name` may be absent in an answer, which is the provider that describes nothing;
the line's response is element 08's (§Output), and the one thing this element does not do is put the offer number into the
catalogue's field.

**One gap the move left open:** `price-changed` moves *every* offer to `101,89`, because the profile carries one amount and not a
per-offer target, while DoD42 observes `OF-1001` up by `2000` against unchanged neighbours. A run that applies that profile must
state which of the two it proves, or the profile gains a per-offer target — recorded at `ProviderOfferClient.MOVED_PRICE`, decided
by its owner.

## Open questions

| ID | Question | Recommendation |
|---|---|---|
| Q20 (new) | when the catalogue publishes `PricesChanged`, may this slice keep a price it read earlier and skip the read on a confirm? | **No — read on every confirm.** A push-to-cache path needs a subscription, a store and an ordering rule for `eventId` (catalog 13 RULE-4/RULE-5), which is a transport decision nobody has taken for shopping; the read is one batch per confirm and the customer is blocked anyway |
| Q21 (new, **answered — D39**) | the catalogue's offer read has never been implemented, so which field names will it use — `productNumber` or `productId`? | **`productNumber`, in this increment and in the port.** The catalogue's own identity for a product is `ids.productNumber` (`docs/specs/catalog/02-offer.md:14`, uniqueness in RULE-11), fulfilment's line is `productNumber` (`services/fulfillment/src/main/java/shop/fulfillment/kernel/OrderLine.java:12-26`), and `productId` (`PRD-75423`) is a catalogue-scoped id that means nothing to fulfilment. A `productId` in an answer is mapped at the **adapter** (§Port), so the port's name is fixed now and the catalogue's future spelling costs one field rename, not a spec change. The field is **optional** in element 04, so the question is also what an answer that states none means: nothing blocks (the line carries the offer's number, element 08 §Output, D61) and the catalogue's own number arrives the day the provider states it |

## Recommendations

1. **Batch, and cache nothing.** Two calls per checkout (one read, one confirm) is the whole budget; a cache without events makes
   `stale` meaningless.
2. **Never fabricate a product number.** `OFFER_DETAILS_MISSING` is what the customer sees — retry once the catalogue answers; an
   invented number is an order fulfilment cannot pick, and a missing one is a `422 ORDER_INCOMPLETE` we caused.
3. **Keep `readAt`** — it is the only evidence that `stale: false` is about a recent instant rather than at boot.
4. **Let the catalogue's adapter land later, alone.** When the offer read exists, only this adapter changes: elements 08, 09, 10,
   11 and 12 stay untouched, which is the entire point of a port.
