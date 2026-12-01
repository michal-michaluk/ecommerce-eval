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
                  productNumber,        # the catalogue's identifier — this port's name for it, mapped at the adapter (D39); absent when the read did not answer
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

## Fields consumed — and nothing else

| Field | Used for | If absent |
|---|---|---|
| `offerId` | matching a snapshot to a handover row | no snapshot answers for it, which is `removed` → `unavailable` with `stale: false` (element 08 B-4/RULE-4) — a failed read answers every requested id (D52), so an absence is never a failure |
| `productNumber` | element 12's `lines[].productNumber`, and `lines[].productNumber` in the read view | the confirm refuses with `OFFER_DETAILS_MISSING`; the view omits the field |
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

`FixtureOfferSnapshotRead` in the checkout slice, seeded per test and per cluster run (D11's pattern, and basket D38's precedent
for the same provider) — the seed is a constructor parameter (D53), so a test states its own offer set while a deployment keeps
the two shipped ones below:

| Seed | What it answers |
|---|---|
| `OF-1001` | `productNumber: "75423"`, `name: "LEGO Star Wars X-Wing"`, `currentPrice: 99890`, `discount: 0`, `available` |
| `OF-1002` | `productNumber: "75375"`, `name: "LEGO Sokół Millennium"`, `currentPrice: 64990`, `discount: 0`, `available` |
| an unseeded id | omitted from the answer → `removed` |
| the fault `catalog: price-changed` | `OF-1001` at `101890` — a re-read that moves the total, i.e. the input `422 PRICE_CHANGED` is decided on; the refusal itself is not asserted by `checkout-api.prove.md` (element 11 Q23) |
| the fault `catalog: unavailable` | a failed read: every requested id `unavailable` with reason `notRead`, `readAt` absent — no exception leaves the adapter (an observation answers an observation, basket 08 §Port) |

The two numbers are the basket contract's own offers (`docs/specs/basket/prototypes/basket-api.prove.md` steps 3-4), so one
fixture serves both contracts and element 11's goldens are the same money the basket hands over.

**A seed carries what the answer states, not only the money.** `Seed(offerId, productNumber, name, currentPrice, currency,
availability)` (D53) is why the three remaining branches element 08 must decide are reachable through this one adapter instead of
a stub per test: an answer in another currency (B-3, RP-7), an explicit `Availability.removed()` snapshot (B-4, RP-6) and an
`outOfStock` seed (element 09's feasibility, G-series) are all data. `productNumber` and `name` may be absent in a seed, which is
the provider that describes nothing. Re-seeding a **cluster** run through `checkout.catalogue.*` waits for the catalogue adapter:
the `checkout.catalogue` block carries the fault alone, because `application.yml`'s block is written by the checkout-process node
and this element may not rewrite it (D46, D53).

## Open questions

| ID | Question | Recommendation |
|---|---|---|
| Q20 (new) | when the catalogue publishes `PricesChanged`, may this slice keep a price it read earlier and skip the read on a confirm? | **No — read on every confirm.** A push-to-cache path needs a subscription, a store and an ordering rule for `eventId` (catalog 13 RULE-4/RULE-5), which is a transport decision nobody has taken for shopping; the read is one batch per confirm and the customer is blocked anyway |
| Q21 (new, **answered — D39**) | the catalogue's offer read has never been implemented, so which field names will it use — `productNumber` or `productId`? | **`productNumber`, in this increment and in the port.** The catalogue's own identity for a product is `ids.productNumber` (`docs/specs/catalog/02-offer.md:14`, uniqueness in RULE-11), fulfilment's line is `productNumber` (`services/fulfillment/src/main/java/shop/fulfillment/kernel/OrderLine.java:12-26`), and `productId` (`PRD-75423`) is a catalogue-scoped id that means nothing to fulfilment. A `productId` in an answer is mapped at the **adapter** (§Port), so the port's name is fixed now and the catalogue's future spelling costs one field rename, not a spec change |

## Recommendations

1. **Batch, and cache nothing.** Two calls per checkout (one read, one confirm) is the whole budget; a cache without events makes
   `stale` meaningless.
2. **Never fabricate a product number.** `OFFER_DETAILS_MISSING` is what the customer sees — retry once the catalogue answers; an
   invented number is an order fulfilment cannot pick, and a missing one is a `422 ORDER_INCOMPLETE` we caused.
3. **Keep `readAt`** — it is the only evidence that `stale: false` is about a recent instant rather than at boot.
4. **Let the catalogue's adapter land later, alone.** When the offer read exists, only this adapter changes: elements 08, 09, 10,
   11 and 12 stay untouched, which is the entire point of a port.
