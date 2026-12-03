# Delivery estimate — the promise, computed from configuration (element 07)

Inputs: a confirmation instant **in the configuration's time zone**, a shipment (warehouse from the
offer, carrier and service from the policy's default lane, destination zone), and the items'
availability. Output: a **calendar date**, the stages that produced it, the calendar it walked, or a
named **reason** why no date exists. Nothing here measures a carrier — every number comes from
`leg-data.prove.md` (Q13, Q14, population out of scope).

Decisions encoded: D16 `calendar_date` · D17 `p50` · D18 the answer carries its computation (dispatch
day, transit days **and the calendar used**) · D19 no horizon cap · D20 a reason for every absent date ·
D21 out-of-stock travels per shipment and names the blocked line · D22 per shipment, never aggregated.

**examples from:** the seeded configuration, calendar projection and lane table this calculation reads
- `leg-data.prove.md`

**example shipment:** one shipment of one offer, as the calculation sees it
```yaml
shipment_id: "S-1"
confirm_at: "2026-12-02T17:40"
warehouse: "WAW-1"
carrier: "DPD"
service: "standard"
delivery_zone: "PL-domestic"
custom_order: false
items:
  - { offer_number: "17215270927", availability: available }
```

## a date is derived from the cut-off, the dispatch day and the lane

**cases of shipment:** confirm time against the cut-off, then working days over the calendar
- #1 `confirm_at: "2026-12-02T17:40"` Wednesday, before the 17:50 cut-off
- #2 `confirm_at: "2026-12-02T18:10"` the same Wednesday, thirty minutes after the cut-off
- #3 `confirm_at: "2026-12-05T10:00"` Saturday, the warehouse is closed
- #4 `confirm_at: "2026-12-24T10:00"` the 24th is a configured holiday
- #5 `delivery_zone: "PL-remote"` a two-day lane
- #6 `{ warehouse: "KRK-1", carrier: "INPOST", service: "locker", confirm_at: "2026-12-03T16:00" }` a 15:00 cut-off missed

**expected:** the date and every stage that produced it
| case of shipment | `dispatch_day` | `transit_days` | `calendar` | `eta_date` | `reason` |
|---|---|---|---|---|---|
| #1 | `2026-12-02` | `1` | `PL-2026w48` | `2026-12-03` | `null` |
| #2 | `2026-12-03` | `1` | `PL-2026w48` | `2026-12-04` | `null` |
| #3 | `2026-12-07` | `1` | `PL-2026w49` | `2026-12-08` | `null` |
| #4 | `2026-12-28` | `1` | `PL-2026w52` | `2026-12-29` | `null` |
| #5 | `2026-12-02` | `2` | `PL-2026w48` | `2026-12-04` | `null` |
| #6 | `2026-12-04` | `2` | `PL-2026w48` | `2026-12-08` | `null` |

## no date is a named answer, never a filled gap

**cases of shipment:** every state that stops the calculation
- #1 `items: [{ availability: outOfStock }]` stock is the delay
- #2 `items: [{ availability: unavailable }]` the offer is withdrawn
- #3 `custom_order: true` made to order, no lane transit applies
- #4 `delivery_zone: "EU-other"` no lane row configured
- #5 `service: "express"` no cut-off configured for the service

**expected:** five reasons, five cases — the vocabulary is closed (D20)
| case of shipment | `eta_date` | `reason` |
|---|---|---|
| #1 | `null` | `OUT_OF_STOCK` |
| #2 | `null` | `UNAVAILABLE` |
| #3 | `null` | `CUSTOM_ORDER` |
| #4 | `null` | `NO_LEG_DATA` |
| #5 | `null` | `NO_CUTOFF_CONFIGURED` |

## the shipment names the blocked line, the other items keep their own status

**cases of shipment:** mixed availability inside one shipment
- #1 `items: [{ offer_number: "17215270927", availability: outOfStock }, { offer_number: "15817326864", availability: available }]` one blocked, one sellable
- #2 `items: [{ availability: available }, { availability: available }]` nothing blocked

**expected:** the reason travels with the blocked offer number, not with the page (D21)
| case of shipment | `eta_date` | `reason` | `blocked_items` |
|---|---|---|---|
| #1 | `null` | `OUT_OF_STOCK` | `[{offer_number: "17215270927", reason: "OUT_OF_STOCK"}]` |
| #2 | `2026-12-03` | `null` | `[]` |

## two shipments are answered independently

**cases of shipment:** one basket, two lanes — never merged into one number (D22)
- #1 `{ shipment_id: "S-1", delivery_zone: "PL-domestic" }` the near lane
- #2 `{ shipment_id: "S-2", delivery_zone: "PL-remote" }` the far lane of the same basket

**expected:** each shipment carries its own date; there is no basket-level field to compare
| case of shipment | `shipment_id` | `eta_date` | `aggregate` |
|---|---|---|---|
| #1 | `S-1` | `2026-12-03` | `null` |
| #2 | `S-2` | `2026-12-04` | `null` |

## the policy's quantile and cap are applied, not assumed

**cases of shipment:** the configuration switches that would change the answer
- #1 `{ quantile: p50, cap: none }` the shipped configuration
- #2 `{ cap: "10 working days" }` a cap the configured policy does not have

**expected:** p50 is the answer; no case is ever truncated by a cap (D17, D19)
| case of shipment | `cap_applied` | `eta_date` | `reason` |
|---|---|---|---|
| #1 | `none` | `2026-12-03` | `null` |
| #2 | `none` | `2026-12-03` | `null` |

## a broken configuration is refused, not silently repaired

**cases of configuration:** the faults a configuration can carry
- #1 `{ delivery-time-configuration: { transit: [{ carrier: DPD, service: standard, delivery_zone: PL-domestic, days: 1, source: configuration }, { carrier: DPD, service: standard, delivery_zone: PL-domestic, days: 2, source: configuration }] } }` the same lane twice
- #2 `{ delivery-time-configuration: { transit: [{ carrier: DPD, service: standard, delivery_zone: PL-domestic, days: 1 }] } }` a row with no `source`
- #3 `{ delivery-time-configuration: { version: 1 } }` two shipments answered under different versions

**expected:** a configuration fault is an error state, never a coin flip
| case of configuration | `config_state` | `error` |
|---|---|---|
| #1 | `invalid` | `DUPLICATE_LANE` |
| #2 | `invalid` | `ROW_WITHOUT_SOURCE` |
| #3 | `mixed_versions` | `MIXED_VERSIONS` |
