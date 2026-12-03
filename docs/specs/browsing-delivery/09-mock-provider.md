# 09 — MockProvider

**Type:** existing external API **we consume** — simulated (D8). **Artifact:**
`prototypes/mock-provider.prove.md` + `prototypes/prove.yaml`.

The only upstream the slice reads. It answers an offer, and the delivery-time-configuration the estimate walks. It exists so
the page and the calculation are runnable now, and so the wire shape the real integration must satisfy
is pinned by executables rather than described in prose.

## Contract

| Route | Answer | Refused with |
| --- | --- | --- |
| `GET /offers/{offerNumber}` | the element-04 object: `identity`, `variants`, `price`, `availability`, `seller`, `fulfilment` | `404 OFFER_NOT_FOUND` |
| `GET /delivery-time-configuration?country=PL` | the element-08 `DeliveryTimeConfiguration`: `version`, `time_zone`, `granularity`, `quantile`, `cap`, `weekend_days`, `holidays`, `default_lane`, `default_delivery_zone`, `cutoffs[]`, `transit[]` | `404 NO_CONFIGURATION` |

## Gate

| Verb | Result |
| --- | --- |
| `prove validate prototypes/mock-provider.prove.md` | exit **0** |
| `prove explain … --format json` | 5 steps: `200` offer, `200` out-of-stock offer, `404`, `200` configuration, `404` |
| `prove run …` | **blocked** — no mock listens on `8090` until this element is implemented. Running is `plan`/`implement` work, not authorship |

## Rules

| Rule | Statement |
| --- | --- |
| RULE-1 | The provider answers **whole objects**; the slice never assembles an offer from parts |
| RULE-2 | An unknown offer or an unconfigured country is a **named refusal**, never a `200` with empty fields |
| RULE-3 | Every transit row carries `source: configuration` — the mock never claims to be measured (D23) |
| RULE-4 | The mock holds no price arithmetic, no calendar logic and no quantile — its five goldens contain no computed value, only literals the configuration states |
| RULE-5 | Folders in the golden are the wire contract: a real catalog must satisfy them unchanged, or the golden changes first |

## Not this element

The estimate (07), the `DeliveryTimeConfiguration` model (08), the routes we expose (10–12).
