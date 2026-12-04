# 05 — BasketDeliveryEstimate (superseded: the basket reads element 07's calculation)

**Role:** **Derived**. This element once fixed an *interface with a hardcoded 2–4 day range* and deferred the algorithm to issue [#71](https://github.com/michal-michaluk/ecommerce-eval/issues/71) (**D16**, **D36**, **D58**). The algorithm now exists: `docs/specs/browsing-delivery/07-delivery-estimate.md` is the calculation, element 13 change 2/4 moves the estimate out of this slice, and the configured range is gone from the code, from `application.yml` and from the deployment's ConfigMap.

What remains of this element is the **basket's contract with that calculation**: what the basket asks, and what a customer sees per shipment. Nothing here decides a rule — every rule is element 07's.

## Interface

```text
ShipmentEstimates.of(items, confirm_at) → [ ShipmentEstimate ]   # one per seller shipment, never fewer, never aggregated

items          = [ { offerId, seller, selected, availability } ]   # the rows the basket stores
confirm_at     = the probe's instant, or the clock's (element 12 RULE-4)
ShipmentEstimate = { seller,
                     eta_date, dispatch_day, transit_days, calendar,   # element 07's answer, D18
                     reason,                                            # one of D20's five, null when a date exists
                     blocked_items: [ { offer_number, reason } ] }      # the lines that stopped it, D21
```

- **Granularity (D22, element 07 RULE-8, element 13 RULE-3):** one answer per **seller shipment**, in the order the shipments are rendered. There is no basket-level date, no latest `to` and no window: two shipments are two entries.
- **A shipment is one seller with at least one counted row** — selected and not `unavailable` (element 04) — so `deliveryEstimates[]` and `shipments[]` are the same list of sellers, index for index.
- **No date is a named answer, never a guess** (D15, D20): an out-of-stock or withdrawn row makes the shipment's date absent with that reason, a made-to-order shipment states `CUSTOM_ORDER`, an offer naming no warehouse or a country with no configuration states `NO_LEG_DATA`. The basket still renders its prices, its rows and its totals.
- **The interface never returns a `Money`** — delivery price is element 04's business, not the estimate's.

## Parameter and value-object origins

| Value object | Values | Origin | Source |
|---|---|---|---|
| `items[]` | offerId, seller, selected, availability | Business concept | element 02, element 06 |
| `confirm_at` | the confirmation instant, in the configuration's `time_zone` | Integration (probe) | element 12 RULE-4, D26 |
| `ShipmentEstimate` | date + its stages, or a reason and its lines | Derived | element 07, element 08 |

## Configuration

| Key | Meaning | Default |
|---|---|---|
| — | **none of this slice's own** | The calculation reads the provider's `delivery-time-configuration` through `DeliveryTimeConfigurationRead` (element 08, element 09): `time_zone`, `weekend_days`, `holidays`, `default_lane`, `default_delivery_zone`, `cutoffs[]`, `transit[]`. `basket.estimate.*` retired with the range it stated. |
| `browsing.estimate.confirm-at-probe` | whether a caller may name the confirmation instant | `false` — a deployment that loses the key answers the clock |

## Interface scenarios

| # | input | expected output |
|---|---|---|
| I1 | one shipment whose rows are all `available`, a configuration that states its lane | a dated answer: dispatch day, transit days, calendar, `eta_date` |
| I2 | one shipment with one row `outOfStock`, others `available` | no date: `reason: OUT_OF_STOCK`, and that row in `blocked_items[]` (D21) |
| I3 | one row `unavailable` | it belongs to no shipment and appears in no answer; the shipments of its basket are answered as without it |
| I4 | no selected row | `deliveryEstimates: []` — nothing is rendered, so nothing is estimated |
| I5 | a country with no configuration, or an offer naming no warehouse | `reason: NO_LEG_DATA`, and an empty-list answer for an empty basket |
| I6 | channel `SMART` | unchanged — SMART changes the **price**, not the date (S6 in element 04) |
| I7 | every selected row blocked | the shipment is still a shipment (it prices), and its answer is a refusal naming the first blocked row's reason |
| I8 | `confirm_at` stated and the probe off | the clock's instant answers; the payload is what the same request without the parameter would answer |

## Open questions

| ID | Question | Status |
|---|---|---|
| Q21 | Is the estimate a day range, a single date, or an hour window? | **Answered twice.** D24/D36/D58 answered *inclusive day range from configuration*; element 07 (D16, D17) answers **one calendar date per shipment, computed**, and that supersedes it |
| Q22 | What is shown when the estimate is `unknown`? | **Answered (D24, D20):** the date is absent and the reason is stated — the basket's rows, prices and totals are untouched |
| Q23 | When is the estimate recomputed? | Each render: the calculation is pure and the confirmation instant is the request's (element 07 §Role, D26) |

## Recommendations

1. **Do not let the estimate feed the price** — `Dostawa od 9,99 zł` comes from `DeliveryRates` (element 04); the estimate only says *when*.
2. **Never aggregate the answers** — a latest day or a window across shipments is the defect element 07 RULE-8 names, and it is what this element's first shape did.
3. **No number of this slice's own** — a key that states a delivery day is configuration pretending to be a calculation, which is why `basket.estimate.*` and its ConfigMap keys are gone.
