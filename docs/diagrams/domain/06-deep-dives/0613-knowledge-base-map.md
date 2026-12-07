# 0613 — The knowledge base's map: the domain as *sourced*, not as built

**Zoom L4 — the second map.** The `ecommerce` collection in the local knowledge base
(`/Users/michal/.agents/knowledge/ecommerce`, 211 markdown files / 29 809 lines) is the only place where this
domain is mapped **before** anyone decided it. It splits the business into six areas, scores every term
`confirmed` / `ambiguous` / `missing`, and keeps a register of what the sources never said. Read it as the
*input* to the code — and read it with one caveat: it is not in the repository and it is stale about the build.

```mermaid
flowchart TD
  ROOT["ecommerce KB — 211 files"]

  subgraph SRC["primitive + vendor tier — 98 files"]
    G1["1 Offer management<br/>21 terms · catalog context"]
    G2["2 Shopping<br/>17 terms"]
    G3["3 Fulfillment<br/>14 terms · order processing"]
    G4["4 Documents<br/>12 terms · WZ · label · CMR"]
    G5["5 Integrations<br/>13 terms · InvenTree · CRM · carriers"]
    G6["6 Spedition<br/>8 terms"]
  end

  subgraph PUB["public tier — 111 files"]
    P1["tax<br/>KSeF · VAT/OSS · Peppol"]
    P2["compliance<br/>EAA · WCAG 2.2 · privacy"]
    P3["post-sale<br/>withdrawal · non-conformity · ADR"]
    P4["delivery research<br/>transit time · delivery cost"]
  end

  ROOT --> SRC
  ROOT --> PUB
  G1 --> P1
  G2 --> P3
  G3 --> P4
  G5 --> P2
```

## Every term carries a status, and a quarter of them are not decided

| Status | Terms | Share | What it means |
|---|---|---|---|
| `confirmed` | 64 | 75 % | a source states it and the definition can be written |
| `ambiguous` | 13 | 15 % | one word, two meanings — `list przewozowy` is both a carrier label and a CMR note; `sales order` is immutable here and full-CRUD in the CRM |
| `missing` | 8 | 9 % | an artifact without a definition — `NIP`, `magazyn`, `spedition`, `revert to previous version` |

The `missing` share concentrates where the sources have **artifacts without definitions**, not where they are
silent about a process — an important distinction for anyone reading a gap as a requirement.
Evidence: `/Users/michal/.agents/knowledge/ecommerce/domain-language/glossar.md:8-17`.

## The five findings the KB asks a reader not to miss

| # | Finding — where the domain stops | Why it matters to the built system |
|---|---|---|
| 1 | **The warehouse cannot reserve for a duration.** InvenTree reserves by *Allocation*; no allocation schema carries a `ttl` or `expires_at`, so an abandoned reservation permanently reduces `Available` and looks exactly like a real commitment | a sweeper must be ours — the running `processing_reservation` table has no expiry either | 
| 2 | **The business wants push per leg; the carriers give polling.** Only InPost publishes status webhooks; DHL24, GLS, Poczta are polling-only, and DPD publishes none | fulfilment's 60-second `CarrierPollingIntegration` is the *only* mechanism, not a fallback |
| 3 | **The basket price/delivery-time formula is not in the sources** — it falls inside a 71 230 ms gap in the transcript, which resumes mid-sentence on "Including discounts." | the repository **decided it anyway** (`docs/specs/basket/05-basket-delivery-estimate.md:3`), which is the one place where spec and source part ways by design |
| 4 | **Two systems claim the order.** The shop makes it immutable; Open Mercato also owns `sales_orders`, with three ownership options and no decision | the frozen order + `orderHash` is the shop's answer; the CRM side is unbuilt |
| 5 | **The deleted derived docs were not merely superseded, they were wrong in places** — 20 contradictions, an arithmetic example that cannot reach its own subtotal | why the repo keeps a register of contradictions instead of trusting earlier prose |

Evidence: `/Users/michal/.agents/knowledge/ecommerce/index.md:309-320`, `/Users/michal/.agents/knowledge/ecommerce/integrations/warehouse-inventree/availability-and-allocation.md:129-138`, `/Users/michal/.agents/knowledge/ecommerce/integrations/spedition-pl/carriers/notification-mechanisms.md:22-32`, `/Users/michal/.agents/knowledge/ecommerce/domain-language/undecided-register.md:21`.

## What the KB covers that neither service does

```mermaid
flowchart LR
  CODE["the two built services<br/>basket · checkout · fulfilment"] -->|"stops at"| EDGE["the boundary of the built domain"]
  EDGE --> A1["regulated money<br/>KSeF · FA(3) · VAT/OSS · Peppol"]
  EDGE --> A2["accessibility<br/>EAA · WCAG 2.2 · EN 301 549"]
  EDGE --> A3["post-sale<br/>withdrawal · non-conformity · ODR"]
  EDGE --> A4["product data<br/>GTIN · GLN · SSCC · schema.org"]
  EDGE --> A5["channel<br/>Google Merchant · Amazon SP-API · Allegro"]
  EDGE --> A6["payments<br/>no provider exists in any source"]
```

None of these has a service, a spec folder or a table in `eval/ecommerce` — they are the domain's *unbuilt
half*, and the KB is the only map of it (`/Users/michal/.agents/knowledge/ecommerce/index.md:142-162`).

## How the KB and the repository have drifted apart

| The KB claims | What the repository shows | Consequence |
|---|---|---|
| the KB lives beside the code | it lives at `~/.agents/knowledge/ecommerce`; `eval/ecommerce` contains **no** `kb/` folder, while `eval/eval-mbank/kb` and `eval/eval-military/kb` both exist | any tool that looks for `eval/ecommerce/kb` finds nothing; the collection is configured by `/Users/michal/.agents/knowledge/.rag/config.yaml:8-10` |
| `services/catalog` is "implemented evidence of the catalog decisions" | on the checked-out tree it is 11 bootstrap files; the 119-file implementation is on `feat/catalog-service` | a reader following the KB's class citations finds deleted packages |
| five primitive materials | `docs/raw/materials/` holds **seven** — `basket.json` and `checkout.json` were added after the index was written | the "five" statements are stale relative to the KB's own newer pages |
| the basket formula can never be known | the repository closed it with a decision and five refusal reasons | the KB reads as permanently undecided; the build says otherwise |
| the catalog spec is D1–D35 | `docs/specs/catalog/spec.md` is a 235-line register; `D41` does not exist there | KB citations into that spec are dangling |

Evidence: `/Users/michal/.agents/knowledge/ecommerce/index.md:241`, `/Users/michal/.agents/knowledge/ecommerce/index.md:365`, `docs/specs/catalog/spec.md:38`, `docs/specs/basket/05-basket-delivery-estimate.md:3`.
