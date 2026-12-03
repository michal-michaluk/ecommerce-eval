# QuotedEta — the delivery sentence the page shows (element 06)

The object element 03 renders as "when it arrives". It carries **no money of its own**: the cost is the
delivery rate the basket slice already owns; this object carries the date, the cut-off, the cost
reference and the condition that made delivery free. `eta_date` is L1 — the quoted day — never the
promise of L2 (D14).

Literals from `docs/raw/UGREEN CM511 … .png`: `Przed mikołajkami (jutro) – kup do 18:00`, `za 0 zł ze
SMART`.

**example eta:** the sentence as the capture shows it
```yaml
eta_date: "2026-12-03"
relative: "jutro"
occasion: "Przed mikołajkami"
cutoff: "kup do 18:00"
cost: { amount: "0,00", currency: PLN }
free_when: "SMART"
reason: null
```

## the sentence is shown only when a date exists

**cases of eta:** the estimate handed over by element 07
- #1 `{ eta_date: "2026-12-03" }` a dated answer
- #2 `{ eta_date: null }` the estimate is unknown and says nothing more
- #3 `{ eta_date: null, reason: "OUT_OF_STOCK" }` stock is the delay
- #4 `{ eta_date: null, reason: "CUSTOM_ORDER" }` made to order
- #5 `{ eta_date: null, reason: "NO_LEG_DATA" }` no lane configured
- #6 `{ eta_date: null, reason: "NO_CUTOFF_CONFIGURED" }` no cut-off for the service
- #7 `{ eta_date: null, reason: "UNAVAILABLE" }` the offer is withdrawn

**expected:** the line exists or it does not; every reason of D20 is carried, none invented
| case of eta | `line_shown` | `shown_reason` | `day` |
|---|---|---|---|
| #1 | `true` | `null` | `2026-12-03` |
| #2 | `false` | `null` | `null` |
| #3 | `false` | `OUT_OF_STOCK` | `null` |
| #4 | `false` | `CUSTOM_ORDER` | `null` |
| #5 | `false` | `NO_LEG_DATA` | `null` |
| #6 | `false` | `NO_CUTOFF_CONFIGURED` | `null` |
| #7 | `false` | `UNAVAILABLE` | `null` |

## the occasion label decorates the day, it never replaces it

**cases of eta:** occasion and relative wording, on a dated answer
- #1 `{ eta_date: "2026-12-03", occasion: "Przed mikołajkami", relative: "jutro" }` both present
- #2 `{ eta_date: "2026-12-03", occasion: null }` no occasion
- #3 `{ eta_date: "2026-12-03", relative: null }` no relative day
- #4 `{ eta_date: "2026-12-03", occasion: null, relative: null }` date only

**expected:** the parts the sentence is composed from — the date is always one of them
| case of eta | `parts` | `line_shown` |
|---|---|---|
| #1 | `["Przed mikołajkami", "jutro", "kup do 18:00"]` | `true` |
| #2 | `["jutro", "kup do 18:00"]` | `true` |
| #3 | `["Przed mikołajkami", "kup do 18:00"]` | `true` |
| #4 | `["kup do 18:00"]` | `true` |

## cost and its condition are stated together

**cases of eta:** what the customer pays for delivery
- #1 `{ cost: { amount: "0,00", currency: PLN }, free_when: "SMART" }` free under a named condition
- #2 `{ cost: { amount: "9,99", currency: PLN }, free_when: null }` a price, no condition named
- #3 `{ cost: null, free_when: null }` the rate is not known
- #4 `{ cost: { amount: "0,00", currency: PLN }, free_when: null }` free without a condition

**expected:** free is always attributable, an unknown price is not printed
| case of eta | `cost_shown` | `free_label` |
|---|---|---|
| #1 | `true` | `za 0 zł ze SMART` |
| #2 | `true` | `null` |
| #3 | `false` | `null` |
| #4 | `true` | `null` |
