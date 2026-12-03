# Leg data — the configuration the calculation reads (element 08)

Reusable declarations only: no steps, no `expected`, no `vars`. Imported by
`delivery-estimate.prove.md`; validate the importer, not this file (a reusable file legitimately has no
`## ` step, so `prove validate` on it alone answers `scenario.no_steps`).

Every number below is **example data**, seeded so the calculation has something to read. Population from
authoritative sources is **out of scope** (Q13, Q14) — these values are named configuration, never a
claim about Polish carriers. The holiday list is illustrative, not the 2026 public-holiday calendar.

**example delivery-time-configuration:** one configuration version — what the shop commits to and the lane the PDP quotes with
```yaml
version: 1
country: PL
time_zone: Europe/Warsaw
granularity: calendar_date
quantile: p50
cap: none
weekend_days: ["SAT", "SUN"]
holidays: ["2026-11-11", "2026-12-24", "2026-12-25", "2026-12-26"]
default_lane: { carrier: DPD, service: standard }
default_delivery_zone: PL-domestic
cutoffs:
  - { warehouse: WAW-1, carrier: DPD, service: standard, time: "17:50" }
  - { warehouse: WAW-1, carrier: DPD, service: smart, time: "18:00" }
  - { warehouse: KRK-1, carrier: INPOST, service: locker, time: "15:00" }
transit:
  - { carrier: DPD, service: standard, delivery_zone: PL-domestic, days: 1, source: configuration }
  - { carrier: DPD, service: smart, delivery_zone: PL-domestic, days: 1, source: configuration }
  - { carrier: INPOST, service: locker, delivery_zone: PL-domestic, days: 2, source: configuration }
  - { carrier: DPD, service: standard, delivery_zone: PL-remote, days: 2, source: configuration }
```

**example calendar:** the working-day projection of the configuration above — derived, never maintained by hand
```yaml
time_zone: Europe/Warsaw
weekend_days: ["SAT", "SUN"]
holidays: ["2026-11-11", "2026-12-24", "2026-12-25", "2026-12-26"]
```

**example legs:** the transit table offered to the customer, one row per lane
```yaml
- { carrier: DPD, service: standard, delivery_zone: PL-domestic, days: 1, source: configuration }
- { carrier: DPD, service: smart, delivery_zone: PL-domestic, days: 1, source: configuration }
- { carrier: INPOST, service: locker, delivery_zone: PL-domestic, days: 2, source: configuration }
- { carrier: DPD, service: standard, delivery_zone: PL-remote, days: 2, source: configuration }
```
