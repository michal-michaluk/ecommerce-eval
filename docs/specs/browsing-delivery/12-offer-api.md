# 12 — OfferApi

**Type:** new external API **we expose**. **Artifact:** `prototypes/offer-api.prove.md` —
`prove validate` exit 0, `prove explain` resolves 4 steps (`200`, `200`, `404`, `401`).

`GET /offers/{offerNumber}` — what element 03 renders: the `OfferContent` object **and** its
`QuotedEta`. One request paints the page; the date is never a second call.

## Contract

| Step | Route | Answer |
| --- | --- | --- |
| 1 | `GET /offers/17215270927?confirm_at=2026-12-02T17:40` | `200` — identity, price, `availability available`, `eta.line_shown true` with `cutoff` and `cost` |
| 2 | `GET /offers/OUT-0001` | `200` — `availability outOfStock`, `eta.line_shown false`, `reason OUT_OF_STOCK` |
| 3 | `GET /offers/00000000000` | `404 OFFER_NOT_FOUND` |
| 4 | `GET /offers/17215270927` without a token | `401` |

## Rules

| Rule | Statement |
| --- | --- |
| RULE-1 | The route answers content **and** date together; a second call to obtain `when` is a defect |
| RULE-2 | An un-arrivable date is carried inside the body (`line_shown: false` + `reason`), never as an HTTP error — the page is still a page (D15, D20) |
| RULE-3 | An offer that does not exist is `404`, distinct from an offer that exists and cannot be shipped |
| RULE-4 | `confirm_at` is a **probe parameter**, not a business input: it is honoured only when `browsing.estimate.confirm-at-probe` is `true` (local and test deployments), and ignored — the clock answers — everywhere else. It exists because element 07 already takes the confirmation instant as an input, and a golden cannot assert a date that moves every midnight (D26) |
| RULE-5 | `OUT-0001` is a seeded fixture owned by the mock provider (element 09, step 2), not a real offer |

## Not this element

The object shape (04), the sentence shape (06), the date (07), the provider we read (09).
