# 0603 — Handover: rows, four totals and a digest that deliberately ignores the clock

**Zoom L4 — handover and revision.** A handover is one immutable record: the identity of the basket and the customer,
the selected rows with their sellers, quantities, availability and prices, the four totals, the per-shipment estimates,
and an identity of its own — `handoverId` equal to the `basketId`, a monotonic `revision`, and a `contentDigest` over
the content **without** the estimates, the instant, the revision or the id. That digest is what makes a repeated
handover of unchanged content the *same* handover: same digest, same revision, nothing written. The edge is a command,
not an event, because the basket must learn whether checkout **took** it — and an event cannot refuse.

```mermaid
flowchart LR
  SEL["selected rows<br/>selection is the only scope"] --> LN["Handover.Line<br/>offerId · seller · quantity · availability<br/>currentPrice · discount · lineTotal"]
  LN --> DG["contentDigestOf<br/>basket-handover-v3 · sha256:"]
  TOT["Totals<br/>productValue · discountValue<br/>delivery · totalWithDelivery"] --> DG
  EST["deliveryEstimates<br/>one per seller shipment"] -. "carried but NOT digested" .-> DG
  DG --> CMP{"digest equals the stored lastHandover?"}
  CMP -->|"yes"| SAME["same handoverId, same revision<br/>nothing written"]
  CMP -->|"no"| BUMP["revision + 1<br/>new LastHandover, GoToCheckout"]
  SAME --> CMD["CheckoutHandovers.accept<br/>in-process command"]
  BUMP --> CMD
  CMD --> RCP["receipt: handoverId · revision · checkoutId"]
```

## What crosses, component by component

| Component | Where it comes from | In the digest |
|---|---|---|
| `handoverId`, `basketId`, `customerId`, `currency` | the aggregate; `handoverId` **is** the `basketId` | `basket` and `customer` — neither `handoverId` nor the top-level `currency` is hashed, each amount carrying its own |
| `revision` | the basket's counter at the moment of the handover | no — a revision alone cannot make a new identity |
| `createdAt` | the instant the handover was recorded | **no** — the clock is not identity |
| `contentDigest` | derived from the content, and re-derived on construction | it **is** the digest |
| `selection[]` | one `Handover.Line` per **selected** row; unselected rows are absent, not zero-quantity | yes, sorted by `offerId` |
| each line's `availability` | the row's decided status, reason and `stale` flag | yes — all three |
| `totals` | the four amounts the basket reported | yes — all four, with `kind` |
| `deliveryEstimates[]` | one `ShipmentEstimate` per seller shipment, dates computed from the clock | **no** — see below |

`services/shopping/src/main/java/shop/shopping/handover/Handover.java:17-27` (the record); the digest column is exactly
what `canonicalFormOf`, below, hashes.

## The estimate is excluded on purpose, and the digest is versioned

```java
private static String canonicalFormOf(String basketId, String customerId, List<Line> selection, Totals totals) {
    StringBuilder canonical = new StringBuilder(record("form", CANONICAL_FORM));
    canonical.append(record("basket", basketId));
    canonical.append(record("customer", customerId));
    selection.stream().sorted(Handover::byOffer).forEach(line -> canonical.append(canonicalLine(line)));
    canonical.append(canonicalTotals(totals));
    return canonical.toString();
}
```

`services/shopping/src/main/java/shop/shopping/handover/Handover.java:80-87`

| Property | Why it is what it is | Evidence |
|---|---|---|
| the digest covers rows and totals, never the estimates | the estimate is derived from the clock; including it would make an untouched basket handed over across midnight a **new** handover | `docs/specs/basket/09-checkout-handover.md:39`, `docs/shopping/business/02-glossary.md:133-135` |
| the canonical form is versioned — `basket-handover-v3` | widening it is a `v4`, never a silent change | `services/shopping/src/main/java/shop/shopping/handover/Handover.java:29` |
| every component is `<length>:<text>`, absent is `-` | so no two different payloads can collide by concatenation | `services/shopping/src/main/java/shop/shopping/handover/Handover.java:113-117` |
| the digest is re-derived on construction | a handover carrying a digest that is not the digest of its own payload cannot be built | `services/shopping/src/main/java/shop/shopping/handover/Handover.java:119-125` |
| a line is hashed in `offerId` order | two identical baskets listing the offers differently are one handover | `services/shopping/src/main/java/shop/shopping/handover/Handover.java:89-91` |

## A repeat of unchanged content keeps its revision

| Step | What happens | Evidence |
|---|---|---|
| compose the digest | from the rows and the totals, before anything is stored | `services/shopping/src/main/java/shop/shopping/basket/BasketEditor.java:97-101` |
| compare with `lastHandover` | equal digest ⇒ the stored identity is returned, `revision` untouched | `services/shopping/src/main/java/shop/shopping/basket/BasketEditor.java:186-188` |
| otherwise record | `revision + 1`, new `LastHandover`, one `GoToCheckout` event | `services/shopping/src/main/java/shop/shopping/basket/BasketEditor.java:179-184` |
| checkout receives a repeat | equal `contentDigest` ⇒ the held receipt is answered and **nothing is written** | `services/shopping/src/main/java/shop/shopping/checkout/CheckoutService.java:48-58` |
| checkout receives an older revision | `HANDOVER_STALE`, with both revisions in the message | `services/shopping/src/main/java/shop/shopping/checkout/CheckoutService.java:80-85` |

`checkoutId` is **not** in the handover: the checkout mints `CO-<8hex>` when it opens the process on the first accepted
handover (`services/shopping/src/main/java/shop/shopping/checkout/CheckoutService.java:60-66`), `reprice` never assigns
it again (`services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessEditor.java:47-57`), and it is answered
in the receipt (`services/shopping/src/main/java/shop/shopping/checkout/CheckoutService.java:87-89`,
`services/shopping/src/main/java/shop/shopping/checkout/CheckoutService.java:101-103`).

## The basket stays `active` and editable until `ordered`

| Fact | Evidence |
|---|---|
| a handover does not touch the basket's state, its rows or its selection | `services/shopping/src/main/java/shop/shopping/basket/BasketEditor.java:89-95` |
| `active → archived` is one method, and it refuses from any other state | `services/shopping/src/main/java/shop/shopping/basket/BasketEditor.java:113-119` |
| the only caller is the archive port's implementation, reached from `ordered` | `services/shopping/src/main/java/shop/shopping/basket/BasketArchiveService.java:22-30`, `services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:131-139` |

## The edge is a command because an event cannot refuse

The basket must learn whether checkout **took** the handover, and it must tell acceptance apart from the two refusals
it has to turn into an HTTP answer.

| Answer | Code | Evidence |
|---|---|---|
| the checkout holds a frozen order | `CHECKOUT_FROZEN`, `422` on the basket's own route | `services/shopping/src/main/java/shop/shopping/checkout/CheckoutService.java:73-78` |
| the revision is older than the one held | `HANDOVER_STALE` | `services/shopping/src/main/java/shop/shopping/checkout/CheckoutService.java:80-85` |
| accepted, with a receipt | — | `services/shopping/src/main/java/shop/shopping/handover/CheckoutHandovers.java:3-6` |

`docs/shopping/system/02-architecture.md:139-142` states the reason in one line, and the split is visible in the code:
the interface is public in the concept package, its implementation package-private in the checkout slice —
`services/shopping/src/main/java/shop/shopping/checkout/CheckoutService.java:19-20`.
