# 08 — LegData

**Role:** **Living configuration** — always editable, the current state is authoritative, and a change
is a new `version` of the same object. It is the only place a number in this slice comes from.

**Artifact:** `prototypes/leg-data.prove.md` — a reusable prove file (declarations only, no steps,
imported by `delivery-estimate.prove.md`). A reusable file is validated through its importer:
`prove validate prototypes/delivery-estimate.prove.md` exits 0; `prove explain` lists
`delivery-time-configuration`, `calendar`, `legs` as imported examples. `prove validate` on the reusable file alone answers
`scenario.no_steps` — expected, not a defect.

## Shape

| Declaration | Fields |
| --- | --- |
| `delivery-time-configuration` | `version`, `country`, `time_zone`, `granularity`, `quantile`, `cap`, `weekend_days[]`, `holidays[]`, `default_lane{carrier, service}`, `default_delivery_zone`, `cutoffs[warehouse, carrier, service, time]`, `transit[carrier, service, zone, days]` |
| `calendar` | `zone`, `weekend_days[]`, `holidays[]` — the projection the calculation actually walks |
| `legs` | `carrier`, `service`, `zone`, `days`, `source` — the table the customer may be offered |

## Rules

| Rule | Statement |
| --- | --- |
| RULE-1 | A lane is identified by the triple `carrier × service × delivery_zone`; two rows with the same triple are a configuration fault (`DUPLICATE_LANE`), not a choice. |
| RULE-2 | A cut-off is identified by the triple `warehouse × carrier × service`. |
| RULE-3 | `holidays` are dates in the configuration's `time_zone`; the `calendar` example is that projection, shown so a case can be walked by hand — it is never maintained separately. |
| RULE-4 | Every row carries `source: configuration` — no row may claim to be measured. Population from authoritative sources is out of scope (D23). Exercised as `a broken configuration…` #2 in element 07. |
| RULE-5 | Changing any number is a new `version`; an estimate never mixes two versions (`MIXED_VERSIONS`). |

## Open

- Which countries beyond `PL` are configured, and by whom — out of scope by D23.
- Weekend operation differs per carrier in reality (`delivery/transit-time/README.md:48`); the model
  allows it per configuration, and the seed states one global weekend.
