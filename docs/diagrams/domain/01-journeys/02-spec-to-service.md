# 02 — Five specifications, three services, one of them empty

**Zoom L1 — the written domain against the built one.** The specs are cut **by increment**, not by service:
five specs, 85 markdown files. Three of them land in `shopping`, one in `fulfilment`, and one — `catalog` — lands in a
service that is **empty on this branch and full on another**: 11 bootstrap files here, 119 files on
`feat/catalog-service`. A reader who trusts the spec folder draws a three-service system; a reader who trusts
the checked-out classpath draws two services and a mock. Both readers are describing the same repository, one
branch apart.

```mermaid
flowchart LR
  subgraph specs["docs/specs — cut by increment"]
    SB["basket<br/>10 elements"]
    SBd["browsing-delivery<br/>15 elements"]
    SC["checkout<br/>15 elements"]
    SK["catalog<br/>14 elements"]
    SF["fulfillment<br/>18 elements"]
  end

  subgraph built["services/*/src/main/java"]
    SH["shop.shopping — 181 files<br/>browsing · basket · checkout<br/>+ 8 shared concept packages"]
    FU["shop.fulfillment — 128 files<br/>processing · parcel · orders · customer · issues · kernel"]
    CA["shop.catalog — 11 files on this branch<br/>tools · mediators · AppConfiguration<br/><b>119 files on feat/catalog-service</b>"]
  end

  SB --> SH
  SBd --> SH
  SC --> SH
  SF --> FU
  SK -.->|"implemented on feat/catalog-service<br/>not on the checked-out tree"| CA
  CA -.->|"nothing to call from here"| SH
```

## The count that makes the point

| Service | `src/main` Java files | Domain packages under the root | Spec files written for it |
|---|---|---|---|
| `shopping` | 181 | `browsing`, `basket`, `checkout` (slices) + `money`, `offer`, `delivery`, `customer`, `handover`, `order`, `payment`, `error`, `tools`, `mediators` | 51 (`basket` + `browsing-delivery` + `checkout`) |
| `fulfillment` | 128 | `processing`, `parcel`, `orders`, `customer`, `issues`, `kernel` + `tools`, `mediators` | 19 |
| `catalog` | 11 (119 on `feat/catalog-service`) | none on this tree — `tools`, `mediators`, `AppConfiguration`, `AppRunner` | 15 |

Evidence:

- `services/catalog/src/main/java/shop/catalog/package-info.java:1` and `services/catalog/src/main/java/shop/catalog/AppRunner.java:7` — the bootstrap: `tools` 7, `mediators` 1, plus `package-info`, `AppConfiguration`, `AppRunner`.
- `git ls-tree -r --name-only feat/catalog-service -- services/catalog/src/main/java` — 119 files, split 28 `pricing`, 23 `offer`, 21 `review`, 15 `reads`, 12 `tools`, 7 `quality`, 5 `mediators`.
- `docs/specs/catalog/17-contexts-inside.md:16-34` — the five contexts `offer`, `pricing`, `review`, `quality`, `reads` exist as a diagram and a set of contracts, not as packages.
- `services/shopping/src/main/resources/application.yml:91-101` — the three read surfaces are answered by **one simulated provider** on `127.0.0.1:8090`.
- `docs/shopping/business/02-glossary.md:183-193` — provider (simulated) and fixture (the basket's own offer read) are two different stand-ins, and a basket and a checkout can state two prices for one offer.

## What the empty catalog still contributes to the domain

The spec is not decoration: the vocabulary the shopping side uses — **offer**, **product number**, **seller**,
**list price**, **current price**, **discounted amount**, **availability**, **fulfilment naming its warehouse** —
is defined in `docs/specs/catalog/02-offer.md` and consumed unchanged by the basket.

```mermaid
flowchart TD
  OFFER["offer (catalog, spec 02)<br/>identity · seller · title · one picture<br/>listPrice · currentPrice · discountedAmount<br/>availability · fulfilment"]
  ROW["basket row (shopping)<br/>stores a last-known copy"]
  PRICE["basket price calculation<br/>product value + discount value + delivery"]
  HAND["handover<br/>rows · sellers · quantities · availability · 4 totals"]
  ORDER["order<br/>product numbers and names, no money"]
  PROC["fulfilment processing<br/>product numbers and quantities"]

  OFFER -->|"copied on add"| ROW
  ROW --> PRICE --> HAND --> ORDER --> PROC
  OFFER -. "the percentage never reaches the basket:<br/>catalog flattens it into an amount" .-> PRICE
```

- the flattening rule: `docs/shopping/business/02-glossary.md:41-43`.
- the order carries no money, only product numbers and names: `docs/shopping/business/02-glossary.md:224-228`.
- the processing is keyed by product number on the scan route: `docs/specs/fulfillment/11-fulfillment-http-api.md:16`.

## Where the increments disagree with each other

| Disagreement | Two readings | Which one the repository holds |
|---|---|---|
| is the catalogue a service or a stand-in | catalog's 15 chapters describe five contexts and a Kafka feed; shopping's pages read three HTTP surfaces from a mock | **both, on different branches** — the implementation is `feat/catalog-service`, the read path on this branch is a mock |
| does out-of-stock block a handover | the event-storming board says non-blocking; the transcript implies a longer delivery | the operator chose **blocking**; `outOfStock` and `unavailable` both block (`docs/shopping/business/02-glossary.md:76-90`) |
| is the delivery estimate a configured range or a computed day | the browsed page once stated a configured span on a top-level field; the calculation states one day per seller shipment | the span was **retired** with the release that introduced the calculation (`docs/shopping/business/02-glossary.md:120-126`) |
| who may look at a customer's order state | a purist reading demands ownership proof; the order carries no customer identity | accepted risk, recorded as a decision (`docs/business/01-domain-overview.md:30-33`) |
| where the business materials live | `README.md` places `raw/` and `api/` at the repository root; neither directory exists — they are `docs/raw/` and `docs/api/` | the `docs/` copies are what every spec cites (`docs/specs/fulfillment/11-fulfillment-http-api.md:13`) |
| how many slices fulfilment has | `services/fulfillment/AGENTS.md:8` says "a kernel and **four** slices" and its table stops at `customer` | five: `issues` is a real package with 4 files, a projection, a controller and the resolver's only route (`services/fulfillment/src/main/java/shop/fulfillment/issues/IssueDashboardController.java:22`) |
