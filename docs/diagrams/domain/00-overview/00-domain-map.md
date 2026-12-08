# 00 — The e-commerce domain in one picture

**Zoom L0 — the whole thing.** One customer's purchase, cut into services by *what each one is allowed to be
wrong about*, not by layer: **shopping** owns intent, **fulfilment** owns what happened to the order afterwards,
**catalog** owns what is for sale. And the repository is cut by **increment branches**, so the three services
are present but not equally: this tree holds all three source trees, yet only shopping (181 files) and
fulfilment (128) have domain code — catalog has 11 bootstrap files here, 119 on `feat/catalog-service`, and that
branch has no shopping at all. Where the code is, the diagram says so.

```mermaid
flowchart LR
  CUST(["Customer"])

  subgraph shop["shopping — intent (implemented, 3 slices)"]
    BROWSING["browsing<br/>3 read routes, writes nothing"]
    BASKET["basket<br/>what the customer means to buy"]
    CHECKOUT["checkout<br/>may the purchase happen, and what exactly"]
  end

  subgraph fulfil["fulfilment — consequence (implemented, 5 slices)"]
    PROC["processing<br/>order → 7 states"]
    PARCEL["parcel<br/>carrier registration + label"]
    READS["orders · customer · issues<br/>read models"]
  end

  subgraph cat["catalog — what is for sale"]
    SPEC["offer · pricing · review · quality · reads<br/><i>119 files on feat/catalog-service<br/>11 bootstrap files on this tree</i>"]
  end

  subgraph ext["counterparts — one is real, three are stand-ins"]
    MOCK["simulated provider<br/>mock.js :8090"]
    INV["InvenTree<br/>stock truth"]
    CAR["Carrier<br/>legs + labels"]
    PAY["payment<br/>fake port"]
    KC["Keycloak OIDC<br/>realm shopping · realm iot"]
  end

  CUST -->|"GET /catalog/{categoryId}<br/>GET /search<br/>GET /offers/{offerNumber}"| BROWSING
  BROWSING --> MOCK
  CUST -->|"PATCH /baskets/{basketId}/items<br/>PATCH /baskets/{basketId}/selection"| BASKET
  BASKET -->|"PATCH /baskets/{basketId}/checkout<br/>(handover)"| CHECKOUT
  CUST -->|"GET·PATCH /checkouts/{basketId}<br/>POST …/confirmation"| CHECKOUT
  CHECKOUT -.->|"price + availability read"| MOCK
  CHECKOUT --> PAY
  CHECKOUT ==>|"POST /orders — the seam"| PROC
  PROC ==> INV
  PARCEL ==> CAR
  PROC --> READS
  READS --> CUST
  SPEC -. "OfferPublished<br/>PricesChanged<br/>ProductRemoved<br/>via Kafka: specified, not wired" .-> BASKET
  KC -. "OIDC" .- shop
  KC -. "OIDC" .- fulfil
```

## The three cuts, and why the seam sits where it does

| Bounded context | Owns | Explicitly does **not** decide | Proof |
|---|---|---|---|
| **shopping** | the basket's content and worth; whether the purchase may happen; the immutable order | whether a product exists or is in stock; whether payment succeeded; whether fulfilment accepts | `docs/shopping/business/01-domain-overview.md:6-13`, `docs/shopping/business/01-domain-overview.md:51-58` |
| **fulfilment** | what happened to the order after checkout: processing, parcel, the label | the order's content; stock truth; any amount of money | `docs/system/01-purpose-and-scope.md:11-14`, `docs/system/01-purpose-and-scope.md:21` |
| **catalog** | offers, pricing, review, quality, the read models | nothing the running system reads — on this branch a simulated provider answers instead | `docs/shopping/business/02-glossary.md:145-149`, `docs/specs/catalog/17-contexts-inside.md:16-34` |

The seam is **`POST /orders`**, and its shape is the domain's real constraint: the order crosses as an
**immutable value object that carries no money**, identified by a `sha256:` **order hash** over its content and
instant, which is what makes a retry the same order instead of a second one.

- shopping side: `services/shopping/src/main/java/shop/shopping/order/Order.java:20`, `services/shopping/src/main/java/shop/shopping/order/Order.java:32-44`, `services/shopping/src/main/java/shop/shopping/checkout/OrderComposition.java:18`
- fulfilment side: `services/fulfillment/src/main/java/shop/fulfillment/kernel/Order.java:55-58`, `services/fulfillment/src/main/java/shop/fulfillment/processing/OrderIntakeService.java:21-29`
- the transport that carries it: `services/shopping/src/main/resources/application.yml:83-84`

## What is real here, and what is a stand-in

| Counterpart | In this repository | Evidence |
|---|---|---|
| catalogue read surface | **simulated** — one container serving the pinned documents (`mock.js` on 8090), configured as `browsing.provider.base-url` | `services/shopping/src/main/resources/application.yml:91-101`, `docs/shopping/business/02-glossary.md:145-153` |
| catalogue service | **on another branch** — `feat/catalog-service` holds the five contexts (119 files); the checked-out tree holds 11 bootstrap files only (`tools`, `mediators`, `AppConfiguration`, `AppRunner`), and `main` holds the same 11 | `services/catalog/src/main/java/shop/catalog/package-info.java:1`, `services/catalog/src/main/java/shop/catalog/AppRunner.java:7`, `docs/specs/catalog/17-contexts-inside.md:16-34` |
| warehouse | **real HTTP adapter** — InvenTree; no token, no adapter, `WAREHOUSE_NOT_WIRED` | `services/fulfillment/src/main/resources/application.yml:28-31` |
| carrier | **real HTTP adapter** — registration and label; no token, `CARRIER_NOT_WIRED` | `services/fulfillment/src/main/resources/application.yml:33-40` |
| payment | **fake answering the port** — the amount is compared in fine units, only the method crosses | `docs/shopping/business/02-glossary.md:229-231` |
| catalogue → shopping events | **specified, not wired** — shopping has no broker dependency; the three snapshot events exist in the spec only | `docs/specs/catalog/17-contexts-inside.md:28-29`, `services/shopping/build.gradle:1` |

## Two maps, one domain

| Map | Covers | Where it lives |
|---|---|---|
| this diagram | what the repository **builds**: three services, their slices, the seams, the decisions taken | `eval/ecommerce/docs/diagrams/domain/` |
| the knowledge base | what the business **says**, before it was decided: 211 files, 85 scored terms, a register of 33 undecided questions, and four regulated areas with no code at all (tax, accessibility, post-sale, channel) | `/Users/michal/.agents/knowledge/ecommerce` — collection `ecommerce`, 2 214 chunks in the local `rag` index (`rag status`) |

The two disagree in twelve provable places and agree on the vocabulary; §[0613](06-deep-dives/0613-knowledge-base-map.md) is the page that holds both.

## The rungs below this page

```mermaid
flowchart TD
  L0["L0 — this page: the domain in one picture"] --> L1["L1 — journeys: how a purchase crosses the services"]
  L1 --> L2["L2 — context map: who is upstream, who conforms"]
  L2 --> L3a["L3 shopping — 3 slices, 8 shared concepts"]
  L2 --> L3b["L3 catalog — 5 contexts, on feat/catalog-service"]
  L2 --> L3c["L3 fulfilment — 5 slices, 7 states"]
  L3a --> L4["L4 — deep dives: money · availability · handover · guard ·<br/>processing states · parcel & carrier · warehouse · exceptions ·<br/>read models · events · data · access · the knowledge base map"]
  L3b --> L4
  L3c --> L4
```
