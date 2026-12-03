# Promise vs reality — three levels that look like one

A buyer sees one sentence ("dostawa jutro – kup do 17:50") and reads it as one fact. Operationally it is three different objects with three different owners, three different units and three different failure modes. Merging them is the most expensive modelling error in this area.

## The three objects

| | L1 quoted ETA | L2 promised delivery date | L3 carrier leg |
| --- | --- | --- | --- |
| Unit | basket / shipment, before payment | shipment, after confirmation | parcel |
| Created by | shop front-end | shop's order confirmation | carrier |
| Time reference | a cut-off clock ("kup do 17:50") | a calendar date | a service label ("next working day") |
| Binding? | no — an invitation, conditional on the cut-off | yes — the shop's own commitment | only where the carrier says "gwarantujemy" |
| Source of the number | our own capture | our own decision + model | carrier claim |
| Label | `sourced` (own capture) | `our decision` | `sourced` (public, claim only) |
| Fails when | cut-off passes while the basket is open | any stage in the model slips | line-haul/last mile slips |

## What our own material shows

| Observation | Verbatim / exact | File | Label |
| --- | --- | --- | --- |
| the **basket** shows no time at all | `notPresent`: "estimated delivery time or date per item or for the basket" | `eval/ecommerce/docs/raw/materials/basket.json` | `sourced` (own capture) |
| the basket shows only a **price** lower bound | "dostawa od 9,99 zł lub za 0,00 zł ze SMART"; summary line "Dostawa od 9,99 zł" | same | `sourced` |
| the **checkout** shows a conditional time promise | `"promise": "dostawa jutro – kup do 17:50"` on the chosen method "Allegro Delivery" / point "Allegro One Box" | `eval/ecommerce/docs/raw/materials/checkout.json` | `sourced` |
| the promise is attached to **a point**, not to the basket | same object also has `"distance": "54 m od adresu"`, `"openingHours": "Godziny otwarcia: całodobowo"` | same | `sourced` |
| promise exists **only after a method is chosen** | `"moreMethodsControl": {"label": "POKAŻ WIĘCEJ METOD DOSTAW", "icon": "chevron-down"}` — alternatives collapsed, one method already chosen | same | `sourced` |

So in the material: price is quoted at basket level as a **lower bound**, time is quoted at checkout level as a **conditional sentence**, and the actual promise is never shown at all — it would be created by the confirmation step, which is `notPresent` ("an order review step, delivery-date confirmation step or payment-provider redirect").

## Out of stock at basket time — the promise is still made

The board and the recording agree, and both say the promise survives the stock problem:

| Evidence | Verbatim | File |
| --- | --- | --- |
| basket policy | "product out of stock (non blocking)" | `eval/ecommerce/docs/raw/materials/eventstorming.json:80` |
| recording, item removed from offer | "we don't want that product magically disappear from the basket of the client, but we want to mark it red or whatever that it is no longer available." | `transcript.json` segment 69 |
| recording, out of stock | "Same if there is out of stock." | segment 70 |
| recording, the consequence for the ETA | "So it's still in the basket, but customers should be aware that we have a stock issues, and he may even still order products which are which we are out of stock, but basically **the delivery time will be longer than client expects**, let's say." | segment 71 |

The speaker states the requirement ("delivery time will be longer than client expects") and then the recording cuts out for 71.23 s (`local-gap-evidence.md`). Nothing in our materials says **how much** longer, or whether the shop must widen the displayed date, hold the shipment, or split it.

| Question the promise must answer | Answer in our materials | Label |
| --- | --- | --- |
| does an out-of-stock line block the shipment? | no — "product out of stock (non blocking)" | `sourced` (board policy) |
| does it change the promised date? | "delivery time will be longer than client expects" — direction only, no rule | `sourced` for the direction, `our decision` for the rule |
| is the buyer told a new date, or a range? | nothing in our materials | no value exists → `our decision` (`open-decisions.md` D5, D6) |
| can the buyer cancel the line without cancelling the shipment? | nothing in our materials | no value exists → `our decision` (D6) |

Practical consequence: a promise computed only from carrier transit time is **wrong by construction** for any basket containing an out-of-stock line, because the delay lives in stage 2 (picking/packing) and has no carrier component at all.

## Why the promise must be per shipment, not per basket

| Fact | Evidence | Label |
| --- | --- | --- |
| the basket is already grouped by seller | `"label": "Przesyłka od UGREEN_POLSKA"`, one `shipments[]` entry per seller | `sourced` (basket.json) |
| checkout keeps the per-shipment unit | `"label": "Przesyłka 1 z 1"`, `"seller": "UGREEN POLSKA"`, `"itemCount": 2` | `sourced` (checkout.json) |
| grouping behaviour for 2+ sellers is unobservable in our captures | ambiguity: "one shipment only, one seller — grouping behaviour for two or more sellers is not observable" | `sourced` (basket.json, derivedChecks) |
| no per-seller delivery split visible | ambiguity: "no per-seller delivery split is visible although the basket allows several sellers" | `sourced` (checkout.json, derivedChecks) |

The structural argument, and it needs no source because it follows from the units: two sellers have two warehouses, two cut-offs, two collections, and possibly two carriers. Any single basket date is either the **maximum** of the shipments (honest, pessimistic) or a blend (dishonest). A basket-level date is a *view* over shipment promises, never a stored value.

| Design | What the buyer sees | Risk |
| --- | --- | --- |
| one date = max(shipment promises) | "everything arrives by X" | late for the fast seller; loses the fast shipment's value |
| one date = min(...) | "from X" | under-promises; complaint when the second parcel arrives later |
| per-shipment dates + basket summary | "arrives in 2 shipments: Thu 3 Dec, Mon 7 Dec" | more UI, zero legal ambiguity |

The third row is the only one consistent with the "Przesyłka od <seller>" grouping our own basket already uses.

## What breaks the promise, and who pays

| Event | Level affected | Visible to buyer? | Who absorbs it |
| --- | --- | --- | --- |
| basket left open past the cut-off | L1 | yes, if the page does not refresh the sentence | nobody — silent disappointment |
| picking backlog | L2 | no, until the date is missed | shop |
| carrier misses collection | L2 | no | shop (relationship), carrier (contract) |
| line-haul delay | L3 → L2 | no | carrier, per contract terms — which were **not** fetched here |
| failed delivery attempt | L2 | yes | shop, unless redelivery is agreed |
| out-of-stock line | L2 | should be, per segment 71 | shop |

## Undecided / not in sources

- Whether the promise is legally a fixed date or an estimate under Polish consumer law — not established here; no statute was fetched on this point.
- Which level owes compensation when a date is missed, and at what threshold — contract/business decision, absent from every source in this set.
- Whether the shop may show a date **range** instead of a date — undecided; note that InPost itself publishes both a 1-day statistic and a 2-day commitment for the same service, which is an argument for showing a range.
- How a partial shipment (one line out of stock) must be communicated — our board says "non blocking", says nothing about the date.
- Whether the quoted ETA must be recomputed client-side at the cut-off instant — no source, pure product decision.
