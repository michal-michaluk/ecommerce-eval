# 07 — DeliveryEstimate

**Role:** **Derived / calculation** — a pure function of a confirmation instant, a shipment's lane and
its items' availability. No clock inside: `now` arrives in the request. No I/O.

**Artifact:** `prototypes/delivery-estimate.prove.md` — a prove data document importing
`leg-data.prove.md`. `prove validate` exits 0, `prove explain` resolves the import, four examples and six
data steps, `prove cases` prints **20 cases**. The document is the specification.

## Inputs and output

| In | Out |
| --- | --- |
| `confirm_at` (in the configuration's `time_zone`), `warehouse` (from the offer's `fulfilment`), `carrier` + `service` (the policy's `default_lane`), `delivery_zone` (the policy's `default_delivery_zone` on a PDP), `items[{offer_number, availability}]`, `custom_order` | `eta_date` (calendar date) · `dispatch_day` · `transit_days` · **`calendar`** (which working-day projection was walked) · `reason` (`null` when a date exists) · `blocked_items[]` |

The output carries the computation, not only the date (D18): a reader can see which stage produced the
day. A front end may render the date alone.

## Rules

| Rule | Statement | Prove family |
| --- | --- | --- |
| RULE-1 | `dispatch_day` = the confirm day when it is a working day **and** the confirm time is before the lane's cut-off; otherwise the next working day | `a promise is a calendar date…` #1–#4, #6 |
| RULE-2 | Counting starts **the day after** the dispatch day — the dispatch day is day zero (`estimation-model.md:40`) | #1, #5 |
| RULE-3 | Working days exclude the configured weekend days **and** the configured holidays | #3 (Saturday), #4 (24 Dec) |
| RULE-4 | `eta_date = add_working_days(dispatch_day, transit_days[carrier, service, zone], calendar)` | all cases |
| RULE-5 | The lane's transit days come from configuration, never from a carrier claim, and never from a measurement (Q13/Q14) | `a broken configuration…` #2 |
| RULE-6 | No date ⇒ a named reason; the answer never fills the gap with an estimate (D15, D20) | `no date is a named answer…` |
| RULE-7 | An out-of-stock or unavailable item makes the **shipment's** date absent with that reason; other items of the shipment do not lose their own status (D21) | `a shipment with one blocked item…` |
| RULE-8 | The estimate is per shipment; nothing aggregates shipments (D22) | `two shipments are answered independently` |
| RULE-9 | Quantile is p50 and there is no horizon cap (D17, D19) | `the policy's quantile and cap are applied` |

## Configuration the calculation reads

`delivery-time-configuration{version, country, zone, granularity, quantile, cap, weekend_days[], holidays[], cutoffs[warehouse × carrier × service → time], transit[carrier × service × delivery_zone → days]}` — modelled here, seeded as example data, never populated by this slice.

## What it does not own

- **Which lane a customer may choose** — the delivery-method choice belongs to the basket and checkout
  slices; this element answers *when* for the policy's default lane, and again per shipment once a method
  is chosen.
- **The price of delivery** — element 06 carries the cost; the estimate carries no money.
- **L2, the date promised after an order exists** — deferred (D14).
- **Calibration** — `Source.observed` needs history this system does not have (M4).

## Open

- **D17** is an assumption: `cool` is not a quantile. p50 until you say p90 or two numbers.
- RULE-2 versus the capture: Allegro prints `jutro` for an order before a 17:50 cut-off, which equals
  `dispatch 0 + 1 working day`. If a lane is ever configured with `days: 0`, RULE-2 forbids it — the
  configuration must not encode same-day delivery as zero transit days.
- **The `calendar` label's week numbering needs ratifying.** `PL-2026w48` for a `2026-12-02` dispatch is
  **one week below ISO-8601** (ISO answers `w49`), and every label of family `a promise is a calendar date…`
  is consistently ISO − 1. The only numbering that reproduces all six is *week 1 begins on the year's first
  Monday-based week of seven whole days*, the week and its year taken from the dispatch day — which is what
  `DeliveryEstimate` publishes. Ratify it here or republish the six labels as ISO: a consumer that knows ISO
  reads `w48` as 23–29 November. A Sunday-anchored first whole week fits the three observed labels too, so
  the goldens alone underdetermine the rule.
