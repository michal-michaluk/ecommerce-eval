# 15 — BasketHandoff

**Type:** simple change (reuse). **Basis:** S6, the basket owns the basket.

The `DODAJ DO KOSZYKA` on the PDP **and on a result row** writes nothing new: both call the route the
basket slice already serves.

## Reused surface

| Piece | Where |
| --- | --- |
| `PATCH /baskets/{basketId}/items/{offerId}` | `basket/BasketItemsController.java:40`, `BasketService.java:131` |
| add semantics (merge into the existing row) | `basket/BasketItem.java:49` |
| answer is the whole basket | `basket/BasketContent.java:42` |
| authority | `SCOPE_customer`, `AppConfiguration.java:78` |

## The one behaviour a PDP must know

`PATCH` needs a `basketId`, and a customer's basket is created on demand by `GET /baskets`
(`BasketService.java:79-84`). So the first add from a cold page is **two calls**: `GET /baskets`, then
`PATCH`. The element states this rather than hiding it; the offer route **never creates a basket
implicitly** (D28) — one route, one meaning, and the basket's own D29 auto-create stays the only place a
basket comes into being.

## Rules

| Rule | Statement |
| --- | --- |
| RULE-1 | No stock is reserved by adding to the basket (basket R6) — proven by the basket's own `noReservationOperations` ArchUnit rule, not restated here |
| RULE-2 | The offer number travels as given by element 04; no re-reading of the offer before the add |
| RULE-3 | A refused add returns the basket's own error vocabulary, not a browsing one |
| RULE-4 | The PDP renders the answer it gets back (the basket), so the customer sees the same numbers the basket will show |

## Not this element

The basket's content rules, its price calculation and its estimate rendering — all of them already
specified in `docs/specs/basket/`.
