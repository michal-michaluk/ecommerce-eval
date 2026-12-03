# 06 — QuotedEta

**Role:** **immutable object** — the delivery sentence one page shows: a day, the cut-off that produced
it, the cost, and the condition that made delivery free. It is L1 only (D14); L2 belongs to the order.

**Artifact:** `prototypes/quoted-eta.prove.md` — `prove validate` exits 0, `prove cases` prints **15
cases** across three families.

## Fields

| Field | Type | Note |
| --- | --- | --- |
| `eta_date` | ISO date or `null` | computed by element 07; never stated by a carrier |
| `relative` | `"jutro" \| "pojutrze" \| …` or `null` | the capture's wording: `(jutro)` |
| `occasion` | string or `null` | `Przed mikołajkami` — decoration, never a substitute for the date |
| `cutoff` | string or `null` | `kup do 18:00` — the lane's cut-off, rendered |
| `cost` | `{amount, currency}` or `null` | the delivery rate; not this element's business to compute |
| `free_when` | string or `null` | `SMART` — free delivery is always attributable to a condition |
| `reason` | enum or `null` | `OUT_OF_STOCK · UNAVAILABLE · CUSTOM_ORDER · NO_LEG_DATA · NO_CUTOFF_CONFIGURED` (D20) |

## Rules

| Rule | Statement | Family |
| --- | --- | --- |
| RULE-1 | No `eta_date`, no line. The object renders as absent — it never fills the space, and a shown line always carries a day (D15) | sentence #1–#7 |
| RULE-2 | An absent line may state `reason`; the item and the page stay | sentence #3, #4 |
| RULE-3 | `occasion` and `relative` decorate the date; neither can replace it | wording #1–#4 |
| RULE-4 | A cost of `0,00` is shown with its condition; free without a nameable condition loses its label but keeps the price | cost #1, #4 |
| RULE-5 | An unknown cost is not printed at all — `null` is not `0,00` | cost #3 |
| RULE-6 | The sentence is L1: it commits to a day, not to a delivery. It never uses a carrier's guarantee wording (KB `promise-vs-reality.md:7-15`) | all |

## What it does not own

- The date — element 07 computes it.
- The delivery price table — the basket slice's element 04 (`DeliveryRates`); this object carries the
  amount it is handed.
- The promised date after an order exists — L2, deferred (D14, #121).

## Open

- The capture never shows a non-zero delivery cost on a PDP (`za 0 zł ze SMART` only), so cost family
  case #2 is written from the basket's `Dostawa od 9,99 zł` rather than from a PDP screenshot.
- Whether the cut-off is printed for every lane or only when it is within the current day is
  unpublished; the document prints it whenever the lane states one.
