## 1 Business domain overview

The shopping service owns three steps of a purchase: browsing what the catalogue sells, the moment between "I
want this" and "I am buying it", and the moment the intent becomes an obligation. Its customer reads a category,
runs a query and opens one offer's page — where the price, the availability and the day it would arrive are
answered together — assembles a basket of offers and quantities, sees what the selection costs including delivery
and when each shipment would arrive; then chooses a delivery method, gives the recipient and any invoice details,
confirms, and receives an order that fulfilment has accepted.

<!-- evidence: docs/specs/basket/index.md:5-8, docs/specs/checkout/index.md:3-5 -->

### 1.1 Who acts, and on what

| Actor | What they do here | What they get back |
|---|---|---|
| Customer | browses, searches, opens an offer, adds it, changes a quantity, removes, ticks and unticks, asks to check out, chooses delivery, gives the recipient, confirms | one answer per action: a page of offers, one offer with its delivery day, the basket with its totals and one estimate per shipment — then the whole checkout page, and finally the order |
| The catalogue (as a counterpart) | describes offers and the calendar behind their dates: a page of them, one of them, the cut-offs and transit days | read by the service on every basket, checkout and catalogue request it answers; this deployment's is a stand-in, not somebody's catalogue |
| Fulfilment (as a counterpart) | receives the frozen order and answers `201` or `200` | a processing reference and its first state; the order itself is never read back |
| The payment service (as a counterpart) | confirms the amount the checkout asks about | a confirmation, or a decline, or no answer at all |
| The CRM (as a counterpart) | holds the customer's address, receives the contact write and the placed order | an answer the checkout never depends on |

The customer never types a price, never types a total and never sees a message from the service: all three slices
answer with amounts and with codes, and the words are the client's to render.

<!-- evidence: services/shopping/src/main/java/shop/shopping/basket/BasketContent.java:17-52, services/shopping/src/main/java/shop/shopping/checkout/CheckoutView.java:51-64, services/shopping/src/main/java/shop/shopping/checkout/OrderIntake.java:7-13 -->

### 1.2 The capabilities this service implements

| Capability | What it means in business terms |
|---|---|
| keep a basket | a customer always has one, and it is theirs alone |
| add and change | the same offer is one row whose quantity is set, never a second row |
| remove | one row, the ticked rows, or everything |
| select | ticking decides what is priced and what crosses to checkout |
| price | the selection's value, its discount, the delivery of each seller's shipment, and the total |
| date | one computed arrival day per seller shipment, or the one reason there is none |
| browse | one category's page of offers, with the counts that let a customer narrow it |
| search | the same page for a query, with the facets the query applied echoed back |
| show an offer | one offer's content and its delivery sentence in one answer |
| judge availability | each row says whether it can be sold, and whether that answer is fresh |
| hand over | the selection crosses to checkout with its identity, its revision and its totals |
| re-price | the checkout re-reads the offers and reports how far the total moved, instead of blocking |
| offer delivery methods | every configured method with its charge, its struck price and its promise, and which of them can carry this content |
| take the recipient | the consignee with an address, a phone and an optional invoice block, reused next time |
| guard the purchase | five conditions judged together, all of them reported, none of them stored |
| create the order | one immutable order per checkout, accepted by fulfilment, replayed and never duplicated |
| archive the basket | an accepted order closes the basket it was composed from |

<!-- evidence: docs/specs/basket/index.md:12-23, docs/specs/checkout/index.md:10-24, services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:37-80 -->

### 1.3 Where the responsibility ends

The basket decides what the customer intends to buy and what that intent is worth. It does not decide whether
a product exists (the catalogue does), whether stock is available (the catalogue's stock answer does), or
whether an order is created (the checkout does). The checkout decides whether the purchase may happen and what
exactly it is — but not whether payment succeeds (the payment service confirms), whether fulfilment accepts the
order (fulfilment answers), or what happens to the order afterwards (fulfilment's own process). Neither slice
reserves stock: an add is a statement of intent, and nothing is held for anybody.

<!-- evidence: docs/specs/basket/index.md:28-31, docs/specs/checkout/index.md:26-33, services/shopping/src/main/java/shop/shopping/basket/BasketEditor.java:22-34 -->

The seam worth stating precisely is the one that changed with this increment. Handing over records that this
selection crossed, at this revision, for these totals — and the basket stays **active and editable** until an
order is accepted, at which point `ordered` archives it. So the two facts a business reader needs are: nothing
is cleared at handover, and everything is closed at `ordered`.

<!-- evidence: services/shopping/src/main/java/shop/shopping/handover/CheckoutHandovers.java:15-18, services/shopping/src/main/java/shop/shopping/basket/BasketArchiveService.java:10-22, docs/specs/checkout/log.md:41 -->
