# 02 — SearchView

**Actor:** Customer. **Artifact:** `prototypes/.storybook/stories/search-view.stories.js` — stories
`search-view--default`, `search-view--empty`, `search-view--filtered`; shots in `prototypes/shots/`.

The query surface: `szukasz „iPhone charger” (2 000 ofert)`, **13** facet groups, a sort control, a
pager, and result rows. It differs from element 01 by the query and by owning the facet column.

## What it shows

| Block | Source | Note |
| --- | --- | --- |
| Query title + count | `ResultSet.total` | `2 000 ofert`; the count is surfaced, never hidden |
| Subcategories | provider taxonomy | with counts: 1945 · 47 · 8 · 1 — they sum to 2001 against `total 2000`, a capture inconsistency recorded in element 05 |
| Facet column | `ResultSet.facets[]` | 13 groups in the capture's order (11 with values, 2 collapsed headers); counts are the provider's |
| Chips row | applied facets | `dostawa przed mikołajkami` and four more |
| Sort control | `ResultSet.sort` | `trafność: największa` |
| Pager | `ResultSet.page`/`pages` | derived, `1 z 34` at 60 per page; the capture's `1 z 6` is a session artefact (element 05) |
| Result row | element 04 + element 06 | title, rating, "N osób kupiło ostatnio", attributes, `dostępne warianty · zobacz N ofert`, price, PAY, delivery sentence, CTA |

## Rules

| Rule | Statement |
| --- | --- |
| RULE-1 | A zero-result combination is an **error state with a way back**, not an empty list (KB `listing-and-facets.md:19`, `:158`) — story `search-view--empty` |
| RULE-2 | Applying a facet changes the count and the pager; the two must never disagree (element 05 RULE-1) |
| RULE-3 | A row whose offer has variants shows `dostępne warianty · zobacz N ofert` and stays **one row** (KB B8) |
| RULE-4 | A row with no delivery date shows no delivery sentence; price and CTA stay (D15) |
| RULE-5 | Facet labels are the provider's words, including jargon — the page does not rename them |

## Not this element

Which facets exist and what the counts mean — element 05. The PDP — element 03.
