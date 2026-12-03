# 03 — OfferDetailView

**Actor:** Customer. **Artifact:** `prototypes/.storybook/stories/offer-detail-view.stories.js` —
stories `offer-detail-view--default`, `--out-of-stock`, `--unavailable`, `--eta-unknown`; shots in
`prototypes/shots/`.

The PDP: one offer, its variants, its price, whether it can be bought, and when it would arrive.

## What it shows

| Block | Source |
| --- | --- |
| Breadcrumb, condition, title, rating, "N osób kupiło" | element 04 `identity` |
| Gallery, similar-products strip | element 04 `media` (provider section) + ad slot |
| Parameter table | element 04 `parameters` (provider section) |
| Seller block | element 04 `seller` |
| Price block, badges, PAY, cashback | element 04 `price` |
| Variant selector | element 04 `variants` |
| Quantity stepper | element 15 — the quantity is the basket's, not the offer's (D9 forbids a stock-capped quantity) |
| `DODAJ DO KOSZYKA` / `KUP I ZAPŁAĆ` | element 15 |
| Delivery sentence + returns | element 06 `QuotedEta` |
| `Ten produkt od innych sprzedających (N)` | element 04 `other_sellers` (provider section), `AggregateOffer` shape (KB `product-detail-presentation.md:74-77`) |
| Rating counters, `parameters`, gallery, returns, other sellers | provider sections of element 04; the minimal prove example carries only identity/variants/price/availability/seller/fulfilment |

## Rules

| Rule | Statement | Story |
| --- | --- | --- |
| RULE-1 | `outOfStock` and `unavailable` disable both CTAs **and state the reason** on the page | `--out-of-stock`, `--unavailable` |
| RULE-2 | An absent delivery date removes the delivery line only — price, variants and CTAs stay | `--eta-unknown` |
| RULE-3 | An incomplete or illegal variant selection offers no price and no hand-off (element 04 RULE-2) | `--default` |
| RULE-4 | The two "bought" counters are rendered from their own fields and never merged | `--default` |
| RULE-5 | Variant dimensions render in the order the provider states them, as captured | all |

## Not this element

The offer object — element 04. The date — element 07. The basket — element 15. The set block
(`Zamów zestaw w jednej przesyłce`) — **Deferred** (Q15), deliberately absent from every story.
