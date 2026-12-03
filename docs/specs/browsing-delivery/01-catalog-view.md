# 01 — CatalogView

**Actor:** Customer. **Artifact:** `prototypes/.storybook/stories/catalog-view.stories.js` — stories
`catalog-view--default`, `catalog-view--loading`; shots in `prototypes/shots/`.

The category surface: the tiles that lead into a category, the sponsored banner, and the curated
carousels. It reads one `ResultSet` (element 05) for anything that is a list of offers. It renders **no facet
column** — that is element 02 — but it does render the paging controls the same object supplies
(`page`, `pages`, and the `404 PAGE_OUT_OF_RANGE` refusal from element 10).

## What it shows

| Block | Source | Note |
| --- | --- | --- |
| Header, search scope, cart badge | layout | `Elektronika` scope; the search button is the click-through to element 02 |
| Category tiles | provider taxonomy | ten tiles in the capture: Komputery … Sprzęt estradowy, studyjny |
| Sponsored banner | ad slot | labelled `Sponsorowane`; not an offer |
| Six carousels | `ResultSet` rows | `Wybrane dla Ciebie`, `Sprawdź dostępne okazje`, `Smart! okazja`, `Może tego szukasz?`, `Rankingi`, `Polecane podkategorie` |
| Offer tile | element 04 + element 06 | price, badge, title, PAY line, delivery sentence |

## Rules

| Rule | Statement |
| --- | --- |
| RULE-1 | A tile that has no delivery date shows no delivery line; the price stays (D15) |
| RULE-2 | A tile may carry no PAY line and no delivery sentence at all — the capture shows a whole carousel like that, and it is rendered as captured, not as an omission |
| RULE-3 | Loading renders skeletons for the carousels only; the header, the tiles and the sponsored banner stay painted because they are not part of the offer read |
| RULE-4 | Every offer tile is a link to element 03 for that offer — the tile is an anchor, not a dead card |

## Not this element

Facets, sorting, paging, the result count — element 05 and element 02.
