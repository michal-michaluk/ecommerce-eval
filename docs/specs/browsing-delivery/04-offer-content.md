# 04 — OfferContent

**Role:** **immutable object** — a read-only projection of what the provider states about one offer.
It has no lifecycle, no editing, no identity of its own beyond `offer_number`, and it never mutates: a
change is a new object handed in by the next read. Element 03 renders it, element 12 serves it.

**Artifact:** `prototypes/offer-content.prove.md` — one `example object` plus five case families of
adjustments. `prove validate` exits 0 · `prove explain` resolves `example object` with cases and five
data steps · `prove cases` prints **21 cases**, each with `state` / `result` / `event`.

## Fields

| Field | Type | Required | Source |
| --- | --- | --- | --- |
| `identity.offer_number` | string | **yes** — no number, no page | provider, `Numer oferty: 17215270927` |
| `identity.title` | string | **yes** — non-empty | provider |
| `identity.product_number` | string | no — the catalogue's product identity, distinct from the offer number; absent renders no product number, it is never derived from the offer number | provider |
| `identity.brand.name` | string | no | provider, `UGREEN` |
| `identity.brand.verified` | boolean | no — `false` means *not verified*, not *unknown* | provider |
| `identity.condition` | `new \| used \| refurbished` | no | provider, `Stan: Nowy` |
| `identity.breadcrumb` | string[] | no — an empty path renders the page without it | provider |
| `variants.attributes` | string[] — dimension names | no — empty means a single-variant offer | provider, `Kolor/Wzór`, `Liczba portów` |
| `variants.selected` | string[] — `"<dimension>#<value>"`, one per dimension | no | **the provider states the currently selected default**; a customer's own pick replaces it client-side |
| `variants.offered` | integer — how many variants the offer carries | no — display only (`+3` in the capture) | provider |
| `price.current` | money string (PLN, 2 decimals) | no — an offer may legally carry no price | provider, `85,67` |
| `price.prior` | money string or `null` | no — used only when it is **higher** than `current` | provider, `cena z 30 dni` |
| `price.badge` | string or `null` | no — `SMART`, absent is not an error | provider |
| `availability` | `available \| outOfStock \| unavailable` | **yes** | provider + stock (D9) |
| `seller.name` | string or `null` | no — `null` renders `unstated` | provider |
| `seller.account_type` | `company \| private` | no | provider |
| `seller.recommends` | percent string or `null` | no — absent means no recommendation is shown | provider, `99,5%` |
| `fulfilment.warehouse` | string | no — the estimate needs it; absent means `NO_LEG_DATA` | provider, `WAW-1` |
| `fulfilment.custom_order` | boolean | no — `true` means no lane transit applies | provider |
| `media[]`, `parameters[]`, `ratings`, `other_sellers`, `returns` | provider sections | no — rendered when present, absent from the minimal prove example | provider |

Two social counters that look like one and are not: `bought_product` (`160 osób kupiło`, by the rating)
and `bought_offer` (`128 osób kupiło tę ofertę`, in the price panel). Both are carried; neither is
derived from the other. They are not part of the prove object because they are not computable.

## Rules — each one is a prove case family

| Rule | Statement | Family |
| --- | --- | --- |
| RULE-1 | The page exists only for an object with `offer_number` and a non-empty `title`; a missing breadcrumb is not a defect | identity |
| RULE-2 | A selection names one offered value per dimension: `complete`, `incomplete` (a dimension open), `illegal` (a value the object does not carry). An incomplete or illegal selection gets **no price and no hand-off**; a single-variant object is `complete` with zero dimensions | variants |
| RULE-3 | `price.prior` is shown only when it is higher than `price.current`; equal or lower prints nothing. A reduction is carried by `PricesChanged` | price |
| RULE-4 | `available` offers the hand-off · `outOfStock` refuses it with that reason · `unavailable` refuses it and the change arrives as `ProductRemoved` | availability |
| RULE-5 | A seller with no stated name renders `unstated`; no recommendation is shown when none is stated; a private seller is never given a company badge | seller |
| RULE-6 | The object is immutable — every case is an adjustment producing a **new** object; nothing in the page writes back | structural: no case can assert it, the type system does |

## What the object does not own

- Which offers exist — catalog publishes them; element 09 mocks the read.
- When the delivery date is — element 07; the object carries no date.
- Result items, facets, ordering — element 05.
- The basket, and any stock reservation — element 15; no read reserves anything (basket R6).

## Open

- **Q15** the set block (`Zamów zestaw w jednej przesyłce`) is **Deferred** — it is not a field here.
- The two captures name variant dimensions in Polish with no shared taxonomy (`Kolor/Wzór`,
  `Liczba portów`, `Liczba urządzeń ładowanych jednocześnie`, `Przewód w zestawie`, `Prąd wyjściowy`).
  They are carried as strings, exactly as captured; a taxonomy would be invented, so none is stated.
