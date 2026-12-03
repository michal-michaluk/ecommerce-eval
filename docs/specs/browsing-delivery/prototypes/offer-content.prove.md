# OfferContent — the object, executable (element 04)

One immutable object, one example instance, and adjustments applied to it — a case never mutates the Each case states the
**state** the object ends in, the **result** a reader may conclude, and the **event** that carries
the change. `expected` is the test; the example is the fixture.

`event` uses the vocabulary this workspace already publishes for a customer-facing change
(`docs/specs/catalog/13-shopping-events.md:21-48`): `OfferPublished`, `PricesChanged`, `ProductRemoved`.
`none` means the change is local to the page (a selection) and no event carries it.

Every literal comes from `docs/raw/UGREEN CM511 15596 Hub USB-C 5w1 3x USB 3.0 HDMI 4K PD 100W,
6941876215966 • Cena • Opinie - Allegro.png` (offer `17215270927`) and
`docs/raw/UGREEN Nexode Air szybka ładowarka sieciowa 65W USB + 2x USB-C PD QC szara,
6941876230426 • Cena • O.png` (offer `15817326864`), read 2026-12-03.

**example object:** the object as the provider states it — one instance, every field the case families name
```yaml
identity:
  offer_number: "17215270927"
  title: "UGREEN Hub Adapter Stacja Revodok USB-C Do 3xUSB USB-C HDMI 4K 30Hz PD 100W"
  brand:
    name: UGREEN
    verified: false
  condition: new
  breadcrumb: ["Allegro", "Elektronika", "Komputery", "Urządzenia sieciowe", "Huby USB"]
variants:
  attributes: ["Kolor/Wzór", "Liczba portów"]
  selected: ["Kolor/Wzór#1", "Liczba portów#5"]
  offered: 14
price:
  current: "85,67"
  prior: null
  badge: SMART
availability: available
seller:
  name: "Oficjalny sklep UGREEN"
  account_type: company
  recommends: "99,5"
fulfilment:
  warehouse: "WAW-1"
  custom_order: false
```

Two of element 04's optional fields carry no case and so are not in that instance: `identity.product_number` is proved by
`OfferContentTest` and element 09's offer read, and `stock` by element 09 RULE-7 and the basket's decision.
## identity — the page exists only for a named offer

**cases of object:** adjustments to identity
- #1 `identity.offer_number: "17215270927"` unchanged
- #2 `{ identity: { offer_number: null } }` the marketplace identity is withheld
- #3 `{ identity: { title: "" } }` an empty name
- #4 `{ identity: { brand: { name: UGREEN, verified: true } } }` the provider verified the brand
- #5 `{ identity: { breadcrumb: [] } }` no category path

**expected:** state · result · event
| case of object | `state` | `result` | `event` |
|---|---|---|---|
| #1 | `renderable` | `shown` | `none` |
| #2 | `unrenderable` | `refused_missing_identity` | `none` |
| #3 | `unrenderable` | `refused_missing_identity` | `none` |
| #4 | `renderable` | `shown` | `none` |
| #5 | `renderable` | `shown_without_breadcrumb` | `none` |

## variants — a selection is complete, incomplete or illegal

**cases of object:** adjustments to the selection
- #1 `{ variants: { selected: ["Kolor/Wzór#1", "Liczba portów#5"] } }` both dimensions chosen
- #2 `{ variants: { selected: ["Kolor/Wzór#1"] } }` one dimension left open
- #3 `{ variants: { selected: ["Kolor/Wzór#1", "Liczba portów#7"] } }` a value the offer does not carry
- #4 `{ variants: { selected: [] } }` nothing chosen
- #5 `{ variants: { offered: 1, attributes: [] } }` a single-variant object

**expected:** state · result · event
| case of object | `state` | `result` | `event` |
|---|---|---|---|
| #1 | `selected` | `offers_handoff` | `none` |
| #2 | `incomplete` | `no_handoff_no_price` | `none` |
| #3 | `illegal` | `refused_unknown_variant` | `none` |
| #4 | `incomplete` | `no_handoff_no_price` | `none` |
| #5 | `selected` | `offers_handoff` | `none` |

## price — a struck price is a reduction or it is nothing

**cases of object:** adjustments to pricing
- #1 `{ price: { current: "85,67", prior: null, badge: SMART } }` no prior price
- #2 `{ price: { current: "47,40", prior: "49,90", badge: SMART } }` a real reduction
- #3 `{ price: { current: "85,67", prior: "85,67", badge: SMART } }` equal
- #4 `{ price: { current: "85,67", prior: "80,00", badge: SMART } }` a prior price below the current
- #5 `{ price: { current: "97,93", prior: null, badge: null } }` a price with no badge

**expected:** state · result · event
| case of object | `state` | `result` | `event` |
|---|---|---|---|
| #1 | `priced` | `price_only` | `none` |
| #2 | `priced` | `price_with_discount_-5%` | `PricesChanged` |
| #3 | `priced` | `price_only` | `none` |
| #4 | `priced` | `price_only` | `none` |
| #5 | `priced` | `price_only_no_badge` | `none` |

## availability — the hand-off is refused, the page stays

**cases of object:** adjustments to availability
- #1 `availability: available`
- #2 `availability: outOfStock`
- #3 `availability: unavailable`

**expected:** state · result · event
| case of object | `state` | `result` | `event` |
|---|---|---|---|
| #1 | `sellable` | `offers_handoff` | `none` |
| #2 | `blocked` | `refused_outOfStock` | `none` |
| #3 | `withdrawn` | `refused_unavailable` | `ProductRemoved` |

## seller — nothing is invented when the provider states nothing

**cases of object:** adjustments to the seller block
- #1 `{ seller: { name: "Oficjalny sklep UGREEN", account_type: company, recommends: "99,5" } }` a company seller with a recommendation
- #2 `{ seller: { name: "mophie 3-in-1", account_type: private, recommends: null } }` a private seller, no recommendation
- #3 `{ seller: { name: null, account_type: company, recommends: null } }` no stated name

**expected:** state · result · event
| case of object | `state` | `result` | `event` |
|---|---|---|---|
| #1 | `seller_stated` | `shows_name_and_recommendation` | `none` |
| #2 | `seller_stated` | `shows_name_no_recommendation` | `none` |
| #3 | `seller_unstated` | `shows_unstated` | `none` |
