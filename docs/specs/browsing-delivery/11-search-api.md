# 11 — SearchApi

**Type:** new external API **we expose**. **Artifact:** `prototypes/search-api.prove.md` —
`prove validate` exit 0, `prove explain` resolves 4 steps (`200`, `200`, `404`, `422`).

`GET /search?q=&page=&sort=&<facet>=` — what element 02 renders. Same `ResultSet` body as element 10.

## Contract

| Step | Route | Answer |
| --- | --- | --- |
| 1 | `GET /search?q=iPhone+charger&page=1&sort=relevance` | `200` — `total 2000`, `query` echoed |
| 2 | `GET /search?q=iPhone+charger&stan=nowe` | `200` — `total 1916`, `applied [{Stan, nowe}]` |
| 3 | `GET /search?q=iPhone+charger&stan=odnowione` | `404 NO_RESULTS` with the applied facet |
| 4 | `GET /search?q=&page=1` | `422 QUERY_REQUIRED` |

## Rules

| Rule | Statement |
| --- | --- |
| RULE-1 | A facet is a query parameter named after its group; the answer echoes what was applied, so the client never reconstructs it |
| RULE-2 | Zero results is `404` under that URL with the applied facets — the UI renders an error state with a way back (element 02 RULE-1) |
| RULE-3 | An empty query is refused (`422`), never widened to "everything" |
| RULE-4 | The facet counts in the answer are the provider's; the route never recomputes them (element 05 RULE-2) |

## Not this element

Facet taxonomy (05), the catalog route (10), the offer route (12).
