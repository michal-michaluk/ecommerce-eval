## 15 Response bodies

This repository declares no schema for a response body, so the tables below are read from the records the
handlers answer with. They are the field-by-field contract a client needs; where the wire form differs from
the record, the record's own documentation says why, and the table repeats it.

<!-- evidence: services/shopping/src/main/java/shop/shopping/basket/BasketContent.java:16-41, services/shopping/src/main/java/shop/shopping/checkout/CheckoutView.java:28-51 -->

### 15.1 The basket

Every basket route that answers content answers this object: the read route and all three command routes.
The list route answers the smaller object in §15.6 instead.

| Field | Type | Always present | Meaning |
|---|---|---|---|
| `basketId` | string | yes | the identity every path carries |
| `state` | `active` \| `archived` | yes | whether the basket is still editable; `ordered` archives it, which is the only way to `archived` |
| `currency` | string | yes | the one currency the basket holds; an offer in another is refused |
| `items[]` | array of row | yes, possibly empty | every row the basket holds, selected or not, in the order they were added |
| `shipments[]` | array of shipment | yes, possibly empty | one group per seller that has at least one counted row |
| `totals` | object | yes | what the selection is worth, as §15.3 |
| `deliveryEstimate` | object or `null` | yes | the inclusive day range, or `null` when there is nothing handable over to estimate |

: The basket content object.

<!-- evidence: services/shopping/src/main/java/shop/shopping/basket/BasketContent.java:42-49, services/shopping/src/main/java/shop/shopping/basket/BasketState.java:8-10 -->

### 15.2 A row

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

<!-- evidence: services/shopping/src/main/java/shop/shopping/basket/BasketContent.java:113-140, services/shopping/src/main/java/shop/shopping/basket/BasketContent.java:153-165 -->

### 15.3 A shipment, the totals and the estimate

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
| deliveryEstimate | `from`, `to` | date | an inclusive range of calendar days; `null` instead of the whole object when nothing is handable over |

: The grouped, summed and dated parts of the basket.

A counted row is a selected row that is not `unavailable`. An `outOfStock` row counts while it is selected —
its price is real, and blocking the handover is the decision of the handover, not of the price. A
`unavailable` row counts for nothing, because a failed read may not silently keep an earlier price in the
total.

<!-- evidence: services/shopping/src/main/java/shop/shopping/basket/BasketPriceCalculation.java:47-74, services/shopping/src/main/java/shop/shopping/basket/BasketContent.java:88-111 -->

### 15.4 How an amount is written

An amount is an object of three components, and the third one is not decoration:

| Component | Type | Meaning |
|---|---|---|
| `amount` | integer | units one digit finer than the currency's minor unit: PLN has two decimals, so `99890` is `99,89 zł` |
| `currency` | string | the ISO-4217 code the amount is in |
| `kind` | `charge` \| `discount` | whether the amount adds to what the customer pays or is the discount reported beside it |

Nothing in a body is rounded: the fine unit is the wire unit, and a client that displays money applies the
one half-up step itself. The one place the `kind` is dropped is a checkout `difference`, where a
`direction` (`same`, `cheaper`, `dearer`) already carries the sign and the amount stays a plain pair.

<!-- evidence: services/shopping/src/main/java/shop/shopping/money/Money.java:32-46, services/shopping/src/main/java/shop/shopping/checkout/CheckoutView.java:68-78 -->

### 15.5 The handover answer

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
| `totals` | object | what the customer pays for that selection, as §15.3 |

: The answer to a handover.

Two fields a client might expect are deliberately absent: the delivery estimate, because checkout re-prices
anyway, and checkout's own identifier, because the answer to a customer is what the basket hands over and
not what the receiving slice called it.

<!-- evidence: services/shopping/src/main/java/shop/shopping/handover/HandoverAnswer.java:9-31, services/shopping/src/main/java/shop/shopping/handover/HandoverAnswer.java:52-63 -->

### 15.6 The list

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

<!-- evidence: services/shopping/src/main/java/shop/shopping/basket/BasketsController.java:36-42, services/shopping/src/main/java/shop/shopping/basket/BasketSummary.java:5-16 -->

### 15.7 The checkout — one answer for the whole page

All three successful checkout routes answer this object: the read, and both `PATCH` routes after they write.
The confirmation answers the smaller object in §15.9.

| Field | Type | Always present | Meaning |
|---|---|---|---|
| `basketId` | string | yes | the key; one basket has one checkout, ever |
| `checkoutId` | string | yes | `CO-` + eight hex, minted once for the handover and stable across revisions — the order number the confirmation screen shows |
| `state` | `open` \| `confirmed` \| `ordered` | yes | the lifecycle state: `confirmed` means the order is frozen and awaiting fulfilment's answer, `ordered` means it was accepted |
| `revision` | integer | yes | the revision of the handover it holds; the confirm states it back and an older one is `409` |
| `currency` | string | yes | the handover's one currency |
| `lines[]` | array of line | yes | the handover re-priced, one line per selected row, as §15.8 |
| `repricedTotals` | object | yes | the checkout's own four amounts, never the handover's: the chosen method's price **replaces** the delivery |
| `paidTotal` | amount or `null` | yes | `null` while `open`; from `confirmed` on, the amount the payment confirmation returned |
| `order` | object or `null` | yes, explicitly `null` while `open` | `orderHash`, `placedAt` and a nested `fulfilment {processingId, state, duplicate}`, present exactly when an order exists |
| `difference` | object | yes | three movements (`productValue`, `delivery`, `totalWithDelivery`) against the handover, each a `direction` and an amount |
| `deliveryOptions[]` | array of option | yes | every configured, enabled method in configured order, as §15.8 |
| `delivery` | object or `null` | yes | the one frozen choice: `methodCode`, `price` and `location {kind, pointId, address}` |
| `recipient` | object or `null` | yes | the stored recipient, and while none is stored the prefill of the customer's last one — `null` only when there is nothing to prefill |
| `guard` | object | yes | `ready`, the ordered `reasons[]` and the `missing[]` payload paths; recomputed on every read while `open`, and `ready: true` with both lists empty once an order exists |

: The whole checkout page in one answer.

<!-- evidence: services/shopping/src/main/java/shop/shopping/checkout/CheckoutView.java:51-64, docs/specs/checkout/11-checkout-http-api.md:46-56 -->

Two facts about this body a client will otherwise get wrong. `order` and `delivery` are **explicitly
`null`**, never absent, so an absent key never means "not chosen". And the guard can name a component the
`recipient` block shows: `missing[]` describes what the checkout **holds**, not what the form displays, so a
prefilled recipient sits beside `missing: ["recipient"]` until the customer saves it.

<!-- evidence: services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:297-321, docs/specs/checkout/log.md:92 -->

### 15.8 A repriced line and a delivery option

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

<!-- evidence: services/shopping/src/main/java/shop/shopping/checkout/RepricedLine.java:38-45, services/shopping/src/main/java/shop/shopping/checkout/CheckoutView.java:144-155, services/shopping/src/main/java/shop/shopping/checkout/CheckoutRepricing.java:25-31 -->

### 15.9 The confirmation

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

<!-- evidence: services/shopping/src/main/java/shop/shopping/checkout/CheckoutView.java:119-141, services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:471-474 -->
