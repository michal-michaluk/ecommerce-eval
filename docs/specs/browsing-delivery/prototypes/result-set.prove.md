# ResultSet — one listing or one query answer (element 05)

One immutable object answering "which offers, in which order, on which page". The catalog view and the
search view render the same object; only the query differs.

Literals come from `docs/raw/Iphone Charger w Elektronika - oferty Allegro.png` read 2026-12-03:
`2 000 ofert`, the twelve facet groups with their counts, `sortowanie trafność: największa`, `1 z 6`.

**example result set:** the object as the capture shows it
```yaml
query: "iPhone charger"
total: 2000
page: 1
page_size: 60
sort: relevance
facets:
  - { group: "Stan", value: "nowe", count: 1916 }
  - { group: "Stan", value: "jak nowe", count: 61 }
  - { group: "Stan", value: "używane", count: 19 }
  - { group: "Stan", value: "uszkodzone", count: 4 }
  - { group: "Miejsce wysyłki", value: "wysyłka z Polski", count: 1931 }
  - { group: "Cena (zł)", value: "25 zł do 50 zł", count: 353 }
  - { group: "Rodzaj oferty", value: "kup teraz", count: 2000 }
applied: []
item_count: 60
```

## paging is derived from the total and the page size

**cases of result set:** the page requested
- #1 `{ page: 1 }` first page
- #2 `{ page: 2 }` second page
- #3 `{ page: 34 }` the last page of 2 000 offers at 60 per page
- #4 `{ page: 35 }` one past the end
- #5 `{ total: 0, item_count: 0 }` nothing to page

**expected:** state · pages · items on the page
| case of result set | `state` | `pages` | `item_count` |
|---|---|---|---|
| #1 | `listed` | `34` | `60` |
| #2 | `listed` | `34` | `60` |
| #3 | `listed` | `34` | `20` |
| #4 | `refused_page_out_of_range` | `34` | `0` |
| #5 | `error_no_results` | `0` | `0` |

## a facet narrows the set, or the set is an error state

**cases of result set:** facets applied
- #1 `applied: []` nothing applied
- #2 `{ applied: [{ group: "Stan", value: "nowe" }], total: 1916 }` one facet, the count it carries
- #3 `{ applied: [{ group: "Stan", value: "nowe" }, { group: "Cena (zł)", value: "25 zł do 50 zł" }], total: 353 }` two facets combined — the Cena bucket's own count (assumption)
- #4 `{ applied: [{ group: "Stan", value: "odnowione" }], total: 0, item_count: 0 }` a facet whose count is zero

**expected:** result · error · http status
| case of result set | `result_count` | `state` | `http_status` |
|---|---|---|---|
| #1 | `2000` | `listed` | `200` |
| #2 | `1916` | `listed` | `200` |
| #3 | `353` | `listed` | `200` |
| #4 | `0` | `error_no_results` | `404` |

## ordering never changes the count

**cases of result set:** the sort requested
- #1 `{ sort: relevance }` the default the capture shows
- #2 `{ sort: price_asc }`
- #3 `{ sort: price_desc }`
- #4 `{ sort: newest }`
- #5 `{ sort: "unknown-key" }` a key the server does not know

**expected:** order applied · count untouched · what happens on an unknown key
| case of result set | `order` | `total` | `state` |
|---|---|---|---|
| #1 | `relevance` | `2000` | `listed` |
| #2 | `price_asc` | `2000` | `listed` |
| #3 | `price_desc` | `2000` | `listed` |
| #4 | `newest` | `2000` | `listed` |
| #5 | `relevance` | `2000` | `listed_default_order` |

## a result item carries the fields a shopper needs

**cases of result set:** one item's payload
- #1 `{ item: { title: "Ładowarka sieciowa DDOO 25W USB-C do Apple z kablem 1,5 m", photo: true, other_options: true, price: "59,00" } }` complete
- #2 `{ item: { title: "…", photo: true, other_options: false, price: "59,00" } }` no other-options hint
- #3 `{ item: { title: "…", photo: false, other_options: true, price: "59,00" } }` no photo
- #4 `{ item: { title: "…", photo: true, other_options: true, price: null } }` no price

**expected:** the four published must-shows (listing-and-facets.md:80-82)
| case of result set | `complete` | `missing` |
|---|---|---|
| #1 | `true` | `null` |
| #2 | `false` | `other_options` |
| #3 | `false` | `photo` |
| #4 | `false` | `price` |

## variations sit under one listing

**cases of result set:** how a second seller for the same product is represented
- #1 `{ item: { title: "…", sellers: 1 } }` one seller
- #2 `{ item: { title: "…", sellers: 4 } }` four sellers of the same product
- #3 `{ item: { title: "…", variants: 14 } }` fourteen variants of one product

**expected:** one row per product, never one row per seller or per variant
| case of result set | `rows` | `affordance` |
|---|---|---|
| #1 | `1` | `null` |
| #2 | `1` | `zobacz 4 oferty` |
| #3 | `1` | `dostępne warianty` |
