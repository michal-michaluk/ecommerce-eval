# 01 — The purchase as one spine through three services

**Zoom L1 — journeys.** Ten steps, and the control of the purchase changes hands exactly twice: the moment the
selection **crosses to checkout** (basket → checkout, same process), and the moment the order **crosses to
fulfilment** (`POST /orders`, another service). Everything before the first crossing is editable; nothing after
the second crossing ever changes.

```mermaid
flowchart TD
  S1["1 · browse<br/>GET /catalog/{categoryId}<br/>GET /search<br/>GET /offers/{offerNumber}"]:::shopping
  S2["2 · assemble<br/>PATCH /baskets/{basketId}/items<br/>PATCH …/items/{offerId}"]:::shopping
  S3["3 · select<br/>PATCH /baskets/{basketId}/selection"]:::shopping
  S4["4 · hand over<br/>PATCH /baskets/{basketId}/checkout"]:::shopping
  S5["5 · re-price + choose<br/>GET /checkouts/{basketId}<br/>PATCH …/delivery · PATCH …/recipient"]:::shopping
  S6["6 · confirm<br/>POST /checkouts/{basketId}/confirmation<br/>state: open → confirmed → ordered"]:::shopping
  S7["7 · execute<br/>POST /orders → processing: pending"]:::fulfill
  S8["8 · claim · pick · pack · ready"]:::fulfill
  S9["9 · parcel + legs<br/>registered on the first scan"]:::fulfill
  S10["10 · delivered"]:::fulfill

  S1 --> S2 --> S3 --> S4 --> S5 --> S6 ==>|"POST /orders<br/>orderHash sha256:"| S7
  S7 --> S8 --> S9 --> S10
  S6 -. "accepted order archives<br/>the basket it came from" .-> S2

  classDef shopping fill:#e7f5ff,stroke:#1971c2,color:#0b3d62;
  classDef fulfill fill:#fff4e6,stroke:#e8590c,color:#7a2e00;
```

## What each step is allowed to change

| Step | Owner | The fact it writes | The fact it may **not** write |
|---|---|---|---|
| 1 browse | shopping `browsing` | nothing — the slice owns no aggregate and no table | any stock reservation |
| 2–3 assemble, select | shopping `basket` | one row per offer, its quantity and `selected` | a second row for the same offer; a price the customer typed |
| 4 hand over | shopping `basket` — `BasketEditor` composes the `handover` concept | the selection crossing: rows, sellers, quantities, availability, four totals, `checkoutId`, `revision`, content digest | nothing is cleared — the basket stays **active and editable** |
| 5 re-price | shopping `checkout` | three movements `same`/`cheaper`/`dearer`; the delivery choice replacing the handover's delivery rate | a refusal for a moved price — a moved price is reported, only confirmation may refuse |
| 6 confirm | shopping `checkout` + `payment` | the frozen order body, its identity and instant, the confirmed amount, `confirmed` | the order number as identity — the identity is `orderHash` |
| 7 execute | fulfilment `processing` | a processing identifier and its first state | the order's content; the delivery method (executed, never renegotiated) |
| 8 claim/pick | fulfilment `processing` | the exclusive claim, per-position scans, readiness | stock truth — the warehouse owns it |
| 9 parcel | fulfilment `parcel` | carrier identity, label bytes, the furthest leg reported | a quantity it computed |
| 10 delivered | fulfilment `processing` | the state `delivered`, written when the last leg arrives; the `customer` slice only projects it | anything about money |

Seams and state sets:

- `docs/shopping/business/01-domain-overview.md:62-65` — handover leaves the basket active; `ordered` archives it.
- `docs/shopping/business/02-glossary.md:169-172` — checkout state set is closed: `open`, `confirmed`, `ordered`; only a definite refusal walks `confirmed → open`.
- `docs/specs/fulfillment/11-fulfillment-http-api.md:13-19` — the seven resource families fulfilment exposes.

## The two handovers, side by side

The domain has **two** handovers and they are not the same kind of thing:

| | basket → checkout | checkout → fulfilment |
|---|---|---|
| trigger | `PATCH /baskets/{basketId}/checkout` | `POST /checkouts/{basketId}/confirmation` → `POST /orders` |
| what crosses | the selection, its totals, availability per row, `checkoutId`, `revision`, digest | the order: lines with product numbers and names, delivery, payment method, invoicing block, instant — **no money** |
| identity | `checkoutId` (stable across revisions) + content digest over rows and totals | `orderHash` = `sha256:` over content **and** instant |
| a repeat is | the same handover, keeping the revision it had | the same order — a unique index on the hash forbids a second processing |
| evidence | `services/shopping/src/main/java/shop/shopping/handover/Handover.java:65-74` | `services/shopping/src/main/java/shop/shopping/checkout/OrderComposition.java:18`, `services/fulfillment/src/main/resources/db/changelog/0003-order-processing.yaml:46-50` |

## Three journeys that were specified and then narrowed

| Journey the material asked for | What the increment actually delivers | Evidence |
|---|---|---|
| the goods issue note (WZ) prints at readiness | the label is served; the goods-issue route answers `401`/`403` because no route is registered — `D15` | `docs/system/01-purpose-and-scope.md:65-68`, `services/fulfillment/src/main/java/shop/fulfillment/AppConfiguration.java:46`, `docs/specs/fulfillment/spec.md:89` |
| one order may split into several parcels | exactly one parcel per processing; a split registration is refused, not approximated | `docs/system/01-purpose-and-scope.md:55-57` |
| the customer path is checked against the order's owner | it is not: the order carries no customer identity, the scope is the only gate — a recorded accepted risk | `docs/business/01-domain-overview.md:26-28` |
