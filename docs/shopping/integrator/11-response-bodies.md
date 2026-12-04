## 18 Response bodies

This repository declares no schema for a response body, so the tables below are read from the records the
handlers answer with. They are the field-by-field contract a client needs; where the wire form differs from
the record, the record's own documentation says why, and the table repeats it.

<!-- evidence: services/shopping/src/main/java/shop/shopping/basket/BasketContent.java:17-52, services/shopping/src/main/java/shop/shopping/checkout/CheckoutView.java:28-65 -->

### 18.1 The basket

Every basket route that answers content answers this object: the read route and all three command routes.
The list route answers the smaller object in §18.6 instead.

| Field | Type | Always present | Meaning |
|---|---|---|---|
| `basketId` | string | yes | the identity every path carries |
| `state` | `active` \| `archived` | yes | whether the basket is still editable; `ordered` archives it, which is the only way to `archived` |
| `currency` | string | yes | the one currency the basket holds; an offer in another is refused |
| `items[]` | array of row | yes, possibly empty | every row the basket holds, selected or not, in the order they were added |
| `shipments[]` | array of shipment | yes, possibly empty | one group per seller that has at least one counted row |
| `totals` | object | yes | what the selection is worth, as §18.3 |
| `deliveryEstimates[]` | array of estimate | yes, possibly empty | one entry per entry of `shipments[]`, in that order — never one date for the basket |

: The basket content object.

There is no basket-level date, no latest day and no window: two shipments are two entries, and an empty
basket answers an empty list rather than a `null` nobody can index.

<!-- evidence: services/shopping/src/main/java/shop/shopping/basket/BasketContent.java:17-52, services/shopping/src/main/java/shop/shopping/basket/BasketState.java:7-9 -->

### 18.2 A row

| Field | Type | Meaning |
|---|---|---|
| `offerId` | string | the offer the row stands for |
| `seller` | string | the seller, which is the shipment the row is grouped into |
| `title` | string | the product title, as the last read described it |
| `picture` | string | one picture URL |
| `quantity` | integer | units, always at least one; zero is not a quantity |
| `selected` | boolean | whether the customer's selection covers this row |
| `availability.status` | `available` \| `outOfStock` \| `unavailable` | what the basket is allowed to say about the offer |
| `availability.stale` | boolean | whether what the row shows is last-known rather than freshly read |
| `currentPrice` | amount | the price one unit is sold at, as the catalog flattened it |
| `discount` | amount | the catalog's flattened discount for one unit, reported and not subtracted a second time |
| `lineTotal` | amount | `currentPrice` at `quantity` — what the row is worth here, not a unit price |

: One row of a basket.

`availability` carries the status and the freshness and nothing else: the reason behind a status is the
basket's business, and a client renders a status rather than branching on why.

<!-- evidence: services/shopping/src/main/java/shop/shopping/basket/BasketContent.java:109-136, services/shopping/src/main/java/shop/shopping/basket/BasketContent.java:149-161 -->

### 18.3 A shipment, its estimate, the totals

| Object | Field | Type | Meaning |
|---|---|---|---|
| shipment | `seller` | string | the seller every row of the group belongs to |
| shipment | `items[]` | array of string | the offer ids that cross in this shipment |
| shipment | `productValue` | amount | the rows' line totals, summed |
| shipment | `delivery` | amount | one rate for this shipment, zero on the SMART channel |
| totals | `productValue` | amount | every counted row's line total, summed |
| totals | `discountValue` | amount | every counted row's discount, summed, reported beside the price |
| totals | `delivery` | amount | the sum of the shipments' rates |
| totals | `totalWithDelivery` | amount | `productValue` plus `delivery` |
| estimate | `seller` | string | whose shipment this answer is — the identity `shipments[]` states |
| estimate | `eta_date` | date, absent when there is none | the day the customer is quoted |
| estimate | `dispatch_day` | date, absent with the date | the day the warehouse hands over |
| estimate | `transit_days` | integer, absent with the date | the lane's working days |
| estimate | `calendar` | string, absent with the date | which working-day projection was walked — `PL-2026w48` |
| estimate | `reason` | enum, absent with the date | why there is no date: one of the five in §18.3.1 |
| estimate | `blocked_items[]` | array of `{offer_number, reason}` | the lines that stopped the date, each with its own reason |

: The grouped, summed and dated parts of the basket.

A counted row is a selected row that is not `unavailable`. An `outOfStock` row counts while it is selected —
its price is real, and blocking the handover is the decision of the handover, not of the price. A
`unavailable` row counts for nothing, because a failed read may not silently keep an earlier price in the
total.

The estimate is **computed, one per shipment, and it states its own computation**. A dated answer carries
`dispatch_day`, `transit_days` and `calendar` and no `reason`; a refusal carries `reason` and no stage of a
computation. Neither shape ever appears beside the other, and no field is a window: a client that wants the
last day the customer may be promised reads `eta_date` of each entry and compares them itself.

<!-- evidence: services/shopping/src/main/java/shop/shopping/basket/BasketContent.java:138-147, services/shopping/src/main/java/shop/shopping/basket/BasketContent.java:163-221, services/shopping/src/main/java/shop/shopping/handover/ShipmentEstimate.java:11-45 -->

#### 18.3.1 The five reasons a date is absent

| `reason` | What it says | Scope |
|---|---|---|
| `OUT_OF_STOCK` | the warehouse has none of that line | the line, named in `blocked_items[]` |
| `UNAVAILABLE` | that line's offer is withdrawn | the line, named in `blocked_items[]` |
| `CUSTOM_ORDER` | the shipment is made to order, so no lane's transit applies | the shipment |
| `NO_LEG_DATA` | no transit row is configured for the shipment's carrier, service and delivery zone | the shipment |
| `NO_CUTOFF_CONFIGURED` | no cut-off is configured for the shipment's warehouse, carrier and service | the shipment |

: The closed set of reasons, and no sixth.

The order of the table is the declaration's, not a precedence. Which reason a shipment gets is decided by the
calculation's own check order — a blocked line first, then the made-to-order flag, then the missing cut-off,
then the missing lane — so a shipment whose warehouse has no cut-off answers `NO_CUTOFF_CONFIGURED` even when
its zone has no lane either. A blocked line's reason is one of the first two and nothing else; the other three
belong to the shipment as a whole and never appear in `blocked_items[]`.

<!-- evidence: services/shopping/src/main/java/shop/shopping/delivery/EstimateReason.java:5-35, services/shopping/src/main/java/shop/shopping/delivery/DeliveryEstimate.java:28-34, services/shopping/src/main/java/shop/shopping/delivery/DeliveryEstimate.java:78-90 -->

### 18.4 How an amount is written

An amount is an object of three components, and the third one is not decoration:

| Component | Type | Meaning |
|---|---|---|
| `amount` | integer | units one digit finer than the currency's minor unit: PLN has two decimals, so `99890` is `99,89 zł` |
| `currency` | string | the ISO-4217 code the amount is in |
| `kind` | `charge` \| `discount` | whether the amount adds to what the customer pays or is the discount reported beside it |

Nothing in a body is rounded: the fine unit is the wire unit, and a client that displays money applies the
one half-up step itself. Two places drop the third component, and neither is an oversight: a checkout
`difference`, where a `direction` (`same`, `cheaper`, `dearer`) already carries the sign, and the offer page's
`eta.cost`, which is the sentence's own two facts — `"0,00"` beside `PLN` — because the sentence prints the
amount, not an accounting entry.

<!-- evidence: services/shopping/src/main/java/shop/shopping/money/Money.java:22-38, services/shopping/src/main/java/shop/shopping/checkout/CheckoutView.java:67-78, services/shopping/src/main/java/shop/shopping/browsing/EtaView.java:59-71 -->

### 18.5 The handover answer

`PATCH …/checkout` answers a projection of what crossed, not the payload itself.

| Field | Type | Meaning |
|---|---|---|
| `handoverId` | string | the handover's identity, which is the basket's |
| `basketId` | string | the basket it was composed from |
| `createdAt` | timestamp | when it was composed; the same instant for a repeated handover |
| `customerId` | string | the owner, as the aggregate stores it — never read from the token |
| `currency` | string | the one currency the basket holds |
| `selection[]` | array of string | the offer ids that crossed, sorted, so two answers of one content are one answer |
| `revision` | integer | the revision of the content that crossed, echoed on a repeat |
| `totals` | object | what the customer pays for that selection, as §18.3 |

: The answer to a handover.

Two fields a client might expect are deliberately absent: the per-shipment delivery estimates, because
checkout re-prices anyway and the estimates are clock-derived, and checkout's own identifier, because the
answer to a customer is what the basket hands over and not what the receiving slice called it.

<!-- evidence: services/shopping/src/main/java/shop/shopping/handover/HandoverAnswer.java:9-41, services/shopping/src/main/java/shop/shopping/handover/HandoverAnswer.java:53-64 -->

### 18.6 The list

`GET /baskets` answers one key, an array. A row is an identity with a state, not a summary of content:
copying the content here would make this route a second place where selection and availability could
disagree with the basket.

| Field | Type | Meaning |
|---|---|---|
| `baskets[]` | array | one row per active basket, the created one included |
| — `basketId` | string | the identity every path carries |
| — `state` | `active` \| `archived` | whether the basket is still editable |
| — `currency` | string | the one currency the basket holds |

: The caller's active baskets.

<!-- evidence: services/shopping/src/main/java/shop/shopping/basket/BasketsController.java:31-42, services/shopping/src/main/java/shop/shopping/basket/BasketSummary.java:17 -->

### 18.7 The checkout — one answer for the whole page

All three successful checkout routes answer this object: the read, and both `PATCH` routes after they write.
The confirmation answers the smaller object in §18.9.

| Field | Type | Always present | Meaning |
|---|---|---|---|
| `basketId` | string | yes | the key; one basket has one checkout, ever |
| `checkoutId` | string | yes | `CO-` + eight hex, minted once for the handover and stable across revisions — the order number the confirmation screen shows |
| `state` | `open` \| `confirmed` \| `ordered` | yes | the lifecycle state: `confirmed` means the order is frozen and awaiting fulfilment's answer, `ordered` means it was accepted |
| `revision` | integer | yes | the revision of the handover it holds; the confirm states it back and an older one is `409` |
| `currency` | string | yes | the handover's one currency |
| `lines[]` | array of line | yes | the handover re-priced, one line per selected row, as §18.8 |
| `repricedTotals` | object | yes | the checkout's own four amounts, never the handover's: the chosen method's price **replaces** the delivery |
| `paidTotal` | amount or `null` | yes | `null` while `open`; from `confirmed` on, the amount the payment confirmation returned |
| `order` | object or `null` | yes, explicitly `null` while `open` | `orderHash`, `placedAt` and a nested `fulfilment {processingId, state, duplicate}`, present exactly when an order exists |
| `difference` | object | yes | three movements (`productValue`, `delivery`, `totalWithDelivery`) against the handover, each a `direction` and an amount |
| `deliveryOptions[]` | array of option | yes | every configured, enabled method in configured order, as §18.8 |
| `delivery` | object or `null` | yes | the one frozen choice: `methodCode`, `price` and `location {kind, pointId, address}` |
| `recipient` | object or `null` | yes | the stored recipient, and while none is stored the prefill of the customer's last one — `null` only when there is nothing to prefill |
| `guard` | object | yes | `ready`, the ordered `reasons[]` and the `missing[]` payload paths; recomputed on every read while `open`, and `ready: true` with both lists empty once an order exists |

: The whole checkout page in one answer.

<!-- evidence: services/shopping/src/main/java/shop/shopping/checkout/CheckoutView.java:51-65, docs/specs/checkout/11-checkout-http-api.md:46-56 -->

Two facts about this body a client will otherwise get wrong. `order` and `delivery` are **explicitly
`null`**, never absent, so an absent key never means "not chosen". And the guard can name a component the
`recipient` block shows: `missing[]` describes what the checkout **holds**, not what the form displays, so a
prefilled recipient sits beside `missing: ["recipient"]` until the customer saves it.

<!-- evidence: services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:297-304, docs/specs/checkout/log.md:92 -->

### 18.8 A repriced line and a delivery option

| Object | Field | Type | Meaning |
|---|---|---|---|
| line | `offerId`, `productNumber`, `name`, `seller` | string | the offer, and the two catalogue facts a handover cannot carry |
| line | `quantity` | integer | units that crossed |
| line | `handoverPrice` | amount | the price the basket handed over |
| line | `currentPrice` | amount | the price the read answered |
| line | `discount` | amount | the read's flattened discount |
| line | `lineTotal` | amount | `currentPrice` at `quantity` |
| line | `state` | `repriced` \| `stale` \| `unavailable` | whether the read answered, failed, or states the offer is gone — the client greys, it never re-decides |
| option | `methodCode`, `name`, `kind` | string | the configured entry; `kind` is `point` or `address` and decides whether a point id or an address is needed |
| option | `price` | amount | the amount charged, the only one that reaches `repricedTotals.delivery` |
| option | `listPrice` | amount or `null` | the amount the page strikes out; `null` on every entry that carries no strike |
| option | `promise` | string | the configured delivery promise, copied verbatim |
| option | `feasible`, `reason` | boolean, string or `null` | the policy's verdict for this content, and its code when excluded |

: One line of the re-pricing and one delivery option.

A `stale` line keeps the handover's price and adds nothing to the total, and it is not a refusal: the read
still answers `200` and a difference is still reported. The confirm is what refuses it, as
`OFFER_DETAILS_MISSING`.

<!-- evidence: services/shopping/src/main/java/shop/shopping/checkout/RepricedLine.java:32-54, services/shopping/src/main/java/shop/shopping/checkout/CheckoutView.java:133-147, services/shopping/src/main/java/shop/shopping/checkout/CheckoutRepricing.java:17-31 -->

### 18.9 The confirmation

| Field | Type | Meaning |
|---|---|---|
| `basketId`, `checkoutId`, `state` | string | the key, the order number and the state the confirm reached |
| `order.orderHash` | string | `sha256:` + hex, the identity of the content and the instant |
| `order.placedAt` | timestamp | when the guarded action passed; minted once and reused by every retry |
| `order.fulfilment.processingId` | string | fulfilment's own reference |
| `order.fulfilment.state` | string | fulfilment's own first state (`pending`), carried verbatim and never mapped onto this service's states |
| `order.fulfilment.duplicate` | boolean | `true` only on the `200` replay of an order fulfilment already holds; never `null` |

: The answer to `POST …/confirmation`.

`201` means this call created the order; `200` means it was already created — by an earlier accepted call
that fulfilment replays, or by this checkout being `ordered` already. Both answers carry the same
`orderHash` and the same `processingId`, which is what "never a second order" means on the wire.

<!-- evidence: services/shopping/src/main/java/shop/shopping/checkout/CheckoutView.java:112-131, services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:470-474 -->

### 18.10 The result set — `GET /catalog/{categoryId}` and `GET /search`

Both list routes answer **one** body, because a category listing and a query answer are the same object with
no view-specific field; only `query` differs between them.

| Field | Type | Meaning |
|---|---|---|
| `query` | string or `null` | the customer's text on a search, `null` for a category listing |
| `total` | integer | how many offers the set holds — the count the page surfaces, and the provider's own number |
| `page` | integer | the page this answer is about, counted from 1 |
| `page_size` | integer | the size this answer used: the deployment's, or the request's override |
| `pages` | integer | how many pages the set has at this size — `ceil(total / page_size)`, derived and refused when it would disagree |
| `sort` | `relevance` \| `price_asc` \| `price_desc` \| `newest` | the order the answer is in — the request's, or the default it fell back to |
| `facets[]` | array of `{group, value, count}` | the facet counts of the set, each the provider's number and never recomputed here |
| `applied[]` | array of `{group, value}` | the facets the customer selected, echoed so the client reconstructs nothing |
| `items[]` | array of item | the rows of this page, in the order the answer is sorted in |
| `item_count` | integer | how many items this page carries — exactly the rows listed |
| `state` | `listed` \| `listed_default_order` | which of the two answering states this body is |
| item | `offer_number` | string | the offer the row links to — the number `GET /offers/{offerNumber}` is read by |
| item | `position` | integer | the row's place on the page, counted from 1 |
| item | `title` | string | the concise title the row shows |
| item | `photo`, `other_options` | boolean, absent when the provider states none | the two must-shows the provider's page may omit |
| item | `price` | amount, absent when none is stated | the offer's amount |
| item | `availability` | `available` \| `outOfStock` \| `unavailable`, absent when none is stated | whether the hand-off is offered |
| item | `sellers`, `variants` | integer, absent when none is stated | how many offers of the product and how many variants — counts that keep a second seller and a variant dimension **on** this row |

: The one body both list routes answer.

Three facts a client must not derive itself. A page past the end is **not** in this body at all: it leaves as
`404 PAGE_OUT_OF_RANGE` with the `page` asked for and the `pages` the set has, and a facet combination that
matched nothing leaves as `404 NO_RESULTS` with the `applied[]` the query carried — both in the error bodies of
§3, never as a `200` with an empty `items[]`. The facet counts are the provider's, taken from the set it
counted, not from the rows on this page. And an absent `photo`, `other_options`, `price` or `availability` is
absent rather than `false` or zero: this deployment's provider states none of them, so a row reports what it
has.

<!-- evidence: services/shopping/src/main/java/shop/shopping/browsing/ResultSetView.java:11-54, services/shopping/src/main/java/shop/shopping/browsing/ResultSetView.java:118-152, services/shopping/src/main/java/shop/shopping/browsing/ResultSetView.java:72-76 -->

### 18.11 The offer page — `GET /offers/{offerNumber}`

One request paints the whole page: the offer's content and its delivery sentence in one body, so the date is
never a second call.

| Field | Type | Meaning |
|---|---|---|
| `identity.offer_number` | string | the offer's number — the one the route is read by |
| `identity.title` | string | the product title |
| `identity.brand` | `{name, verified}` or absent | the brand and whether it is verified; `verified: false` means not verified, never unknown |
| `identity.condition` | `new` \| `used` \| `refurbished` or absent | the provider's condition word, mapped onto these three and no others |
| `identity.breadcrumb[]` | array of string | the category path, empty when the provider states none |
| `variants.attributes[]` | array of string | the dimension names, empty for a single-variant offer |
| `variants.selected[]` | array of string | the selected `"<dimension>#<value>"` per dimension, empty for a single-variant offer |
| `variants.offered` | integer or absent | how many variants the offer carries |
| `price.current` | string or absent | the amount one unit is sold at, as `pl-PL` prints it — `"85,67"` |
| `price.prior` | string or absent | the prior amount, present only when it really is a reduction |
| `price.badge` | string or absent | the provider's badge — `SMART` is the one the delivery rate reads |
| `availability` | `available` \| `outOfStock` \| `unavailable` | whether the hand-off is offered |
| `seller` | `{name, account_type, recommends}` or absent | who sells it; `account_type` is `company` or `private` |
| `eta.eta_date` | date or `null` | the quoted day — L1, a day and not a delivery |
| `eta.line_shown` | boolean | whether the page prints the sentence — true exactly when `eta_date` is there |
| `eta.cutoff` | string or absent | the lane's cut-off as printed — `kup do 18:00` |
| `eta.cost` | `{amount, currency}` or absent | what delivery costs on this line — the amount as the sentence prints it, beside its currency |
| `eta.free_when` | string or absent | the condition delivery is free under — `SMART`; present only beside a cost of `0,00` |
| `eta.reason` | enum or absent | why the sentence is not shown: one of the five in §18.3.1 |

: The whole offer page in one answer.

An offer that cannot be shipped is still a page: `eta.line_shown` is `false`, `eta_date` is `null`, the
cut-off and the cost are absent because they decorate a day that does not exist, and `eta.reason` names one of
the five. Only an offer nobody sells is an HTTP absence — `404 OFFER_NOT_FOUND`, in the service's one refusal
envelope, so the number travels as `offerId` even though the page states it as `identity.offer_number`. One code
and one field for both slices, because the fact is the same one: there is no such offer. `media`, `parameters`, `ratings`, `other_sellers` and `returns` are absent from this body on purpose: no
golden of the provider states any of them, so their shape would be invented here, and the stock count is
deliberately off the page.

The one request parameter is a **probe**: `confirm_at` reaches the calculation only while the deployment sets
`browsing.estimate.confirm-at-probe`, which the local and test deployments do and the shipped configuration
does not. Everywhere else the field is ignored and the service's own clock answers, so a production page can
never quote a date a caller chose. Its format is `2026-12-02T17:40` — a local date time in the configuration's
own zone, never an instant with an offset — and a text that is no calendar time is answered `400` with
`{"errors": [{"field": "confirm_at", "message": …}]}`, the one probe this service parses rather than binds.

<!-- evidence: services/shopping/src/main/java/shop/shopping/browsing/OfferView.java:27-66, services/shopping/src/main/java/shop/shopping/browsing/EtaView.java:11-39, services/shopping/src/main/java/shop/shopping/browsing/EstimateProbe.java:8-47, services/shopping/src/main/java/shop/shopping/BasketErrorAdvice.java:152-169, services/shopping/src/main/resources/application.yml:104-109 -->
