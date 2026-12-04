# 09 — MockProvider

**Type:** existing external API **we consume** — simulated (D8). **Artifact:**
`prototypes/mock-provider.prove.md` + `prototypes/prove.yaml`.

The only upstream the slice reads. It answers an offer, the delivery-time-configuration the estimate walks,
and the two result sets the listing and the query surface render. It exists so
the page and the calculation are runnable now, and so the wire shape the real integration must satisfy
is pinned by executables rather than described in prose.

**Runtime and owner:** one container, no logic — `prototypes/mock/mock.js` serves the eight bodies
of `prototypes/mock-provider.prove.md` verbatim on `8090` (D24). It runs beside shopping as the
Deployment+Service `mock-provider` (`.agents/skills/run-apps/manifests/mock-provider/`); the slice reads
it at `browsing.provider.base-url`, set per environment (`manifests/shopping/kustomization.yaml`).

## Contract

| Route | Answer | Refused with |
| --- | --- | --- |
| `GET /offers/{offerNumber}` | the element-04 object: `identity`, `variants`, `price`, `availability`, `stock`, `seller`, `fulfilment` | `404 OFFER_NOT_FOUND` |
| `GET /delivery-time-configuration?country=PL` | the element-08 `DeliveryTimeConfiguration`: `version`, `time_zone`, `granularity`, `quantile`, `cap`, `weekend_days`, `holidays`, `default_lane`, `default_delivery_zone`, `cutoffs[]`, `transit[]` | `404 NO_CONFIGURATION` |
| `GET /catalog/{categoryId}?page=&sort=` | the offered page: `query`, `total`, `page`, `sort`, `facets[]`, `items[]` | — |
| `GET /search?q=&<facet>=` | the same shape, `query` echoed; `total: 0` is an answer | — |

**The offer document's `identity` carries the catalogue's `product_number`** as element 04 states it
(`04-offer-content.md` §Fields, correction C11): optional and provider-stated, never derived from `offer_number`. No step of
`prototypes/mock-provider.prove.md` names `OF-1001` or `OF-1002` — the two offers the checkout contract reads — so this field is
pinned by element 04's table and by `browsing/ProviderOfferReadTest`, not by a golden. A real catalog that spells it otherwise
would pass every gate here and only fail the checkout contract run; closing that gap means a ninth step asserting one of those
two documents, which is a contract change and is left to the owner (§C11).

## Gate

| Verb | Result |
| --- | --- |
| `prove validate prototypes/mock-provider.prove.md` | exit **0** |
| `prove explain … --format json` | 8 steps: `200` offer, `200` out-of-stock offer, `404`, `200` configuration, `404`, `200` catalog, `200` search, `200` empty search |
| `prove run …` | **blocked** — no mock listens on `8090` until this element is implemented. Running is `plan`/`implement` work, not authorship |

## Rules

| Rule | Statement |
| --- | --- |
| RULE-1 | The provider answers **whole objects**; the slice never assembles an offer from parts |
| RULE-2 | An unknown offer or an unconfigured country is a **named refusal**, never a `200` with empty fields |
| RULE-3 | Every transit row carries `source: configuration` — the mock never claims to be measured (D23) |
| RULE-4 | The mock holds no price arithmetic, no calendar logic and no quantile — its five goldens contain no computed value, only literals the configuration states |
| RULE-5 | Folders in the golden are the wire contract: a real catalog must satisfy them unchanged, or the golden changes first |
| RULE-6 | The result-set answers carry `total`, `facets[]` and `items[]` only. `page_size` and `pages` are ours and derived on every answer (element 05 RULE-1) — the provider states no page arithmetic. The seeded facet column is example data, not the capture's 13 groups |
| RULE-7 | The offer object carries `stock{units}`, the count the basket's availability decision will read once it shares the one offer read (element 13 change 3, spec C13) — **no production code reads it today**, the decision reading the basket's own observation instead (spec C14) — and D9 keeps it off the PDP wire, so no view ever receives a count |

## Not this element

The estimate (07), the `DeliveryTimeConfiguration` model (08), the routes we expose (10–12).
