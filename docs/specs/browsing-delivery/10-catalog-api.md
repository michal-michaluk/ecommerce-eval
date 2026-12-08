# 10 — CatalogApi

**Type:** new external API **we expose**. **Artifact:** `prototypes/catalog-api.prove.md` —
`prove validate` exit 0, `prove explain` resolves 5 steps (`200`, `404`, `200`, `200`, `401`).

`GET /catalog/{categoryId}?page=&sort=` — what element 01 renders. Authority: `SCOPE_customer`, the
only scope `services/shopping` knows (`Scopes.java:10`), so the route needs no new realm scope.

## Contract

| Step | Route | Answer |
| --- | --- | --- |
| 1 | `GET /catalog/elektronika?page=1&sort=relevance` | `ResultSet` — `total 2000`, `pages 34`, `sort relevance`, `state listed` |
| 2 | `GET /catalog/elektronika?page=99` | `404 PAGE_OUT_OF_RANGE` with `page` and `pages` |
| 3 | `GET /catalog/elektronika?sort=most-liked` | `200`, `sort relevance`, `state listed_default_order` |
| 4 | `GET /catalog/elektronika?page=1&page_size=120` | `200`, `page_size 120`, `pages 17` |
| 5 | `GET /catalog/elektronika?page=1` without a token | `401` |

## Rules

| Rule | Statement |
| --- | --- |
| RULE-1 | The body is the `ResultSet` of element 05 — no view-specific fields, so element 02 can share it. A golden asserts the **whole** body: `prove` 1.0.0 compares key sets in both directions and cannot express a subset, and an `ignore:` list would drop the must-shows element 05 RULE-4 exists to pin (C12) |
| RULE-2 | A page past the end is `404`, never a clamp to the last page (element 05 RULE-1) |
| RULE-3 | An unknown sort key is not an error: it falls back to `relevance` and states `listed_default_order` |
| RULE-4 | Missing or scoped-out authority is `401`/`403` **before** any read — the route never reads then refuses |
| RULE-5 | `page_size` is server configuration and appears in the answer; a request may override it and the answer states the override (step 4) |

## Not this element

The objects (04, 05, 06), the estimate (07), the search route (11), the offer route (12).
