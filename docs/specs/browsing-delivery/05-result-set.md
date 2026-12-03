# 05 — ResultSet

**Role:** **immutable object** — one listing or one query answer: which offers, in which order, on which
page, with the facet counts that produced that answer. Element 01 and element 02 render the same
object; only the query differs.

**Artifact:** `prototypes/result-set.prove.md` — `prove validate` exits 0, `prove cases` prints **21
cases** across five families (paging, facets, ordering, result item, one row per product).

## Fields

| Field | Type | Note |
| --- | --- | --- |
| `query` | string or `null` | `null` for a category listing, `"iPhone charger"` for a search |
| `total` | integer | the count surfaced to the customer (`2 000 ofert`) |
| `page`, `page_size` | integer | `page_size` is configuration, never invented per request |
| `pages` | integer | derived: `ceil(total / page_size)` |
| `sort` | `relevance \| price_asc \| price_desc \| newest` | unknown key falls back to `relevance` |
| `facets[]` | `{group, value, count}` | the 13 groups of the capture; counts are the provider's |
| `applied[]` | `{group, value}` | what the customer selected |
| `items[]` | result item | see RULE-4 |
| `item_count` | integer | how many items this page carries — distinct from `items[]` |
| `state` | `listed \| listed_default_order \| refused_page_out_of_range \| error_no_results` | what the answer is, asserted by every golden |
| `item.position`, `item.title`, `item.photo`, `item.other_options`, `item.price`, `item.availability`, `item.ratings` | — | the published must-shows plus the observed extras |

## Rules

| Rule | Statement | Family |
| --- | --- | --- |
| RULE-1 | `pages = ceil(total / page_size)`; a page past the end is refused, never clamped to the last page | paging #3, #4 |
| RULE-2 | A facet narrows the set and its own count is not recomputed by us — it is the provider's number | facets #2 |
| RULE-3 | A combination with **no results is an error state** and carries HTTP `404` under that URL, not an empty list (KB `listing-and-facets.md:19`, `:158`) | facets #4 |
| RULE-4 | A result item carries at least: concise title, photo, indication of other available options, price (KB `listing-and-facets.md:80-82`). Ratings, availability and a quick-view are observed but not required | result item |
| RULE-5 | Ordering never changes `total`; an unknown sort key falls back to `relevance` and says so in `state` | ordering #5 |
| RULE-6 | Variations sit under one listing; a second seller for the same product is a `zobacz N ofert` affordance, not a second row (KB B8) | one row per product |

## Known conflict in the capture

`2 000 ofert` beside `1 z 6` cannot both be true with any sane page size: 2 000 / 6 ≈ 334 per page.
The document therefore derives `pages` from `total` and `page_size` and records **60** as the seeded
`page_size` (assumption). The capture's `1 z 6` is treated as a rendering artefact of the session, not
as a rule.

## What it does not own

- The facet taxonomy and which groups exist — the provider states them; this object renders them.
- The offer itself — element 04 supplies the item's content.
- The delivery sentence — element 06.

## Open

- Whether `page_size` is per category, per channel or global is a configuration question nobody published;
  the knowledge base lists the unpublished listing choices at `listing-and-facets.md:164-168` and `:191-195`.
- Infinite scroll vs paging: the capture shows paging (`1 z 6`); the knowledge base allows infinite
  loading only under ~40 items per page with a clear count (KB `:108-110`). Paging is chosen here.
