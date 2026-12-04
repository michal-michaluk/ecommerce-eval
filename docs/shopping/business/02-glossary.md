## 2 Glossary

One definition per term, in the sense this service uses it. Where the same word means something else in a
neighbouring system, the other meaning is recorded and rejected.

<!-- evidence: services/shopping/src/main/java/shop/shopping/money/Money.java:9 -->

### 2.1 The basket

**Basket** — one customer's editable collection of offers, quantities and a selection, in one currency,
belonging to exactly one customer. A customer has exactly one active basket in this increment; the plural
reading is deferred, though the schema keeps the archived ones.

<!-- evidence: services/shopping/src/main/java/shop/shopping/basket/BasketEditor.java:36-41, docs/specs/basket/log.md:112 -->

**Row** (also *item*) — one offer inside a basket, with a quantity of at least one, a selected flag, the
availability the service last decided, and the last-known description and prices. An offer appears at most
once in a basket: a repeated add merges into the existing row rather than creating a second one.

<!-- evidence: services/shopping/src/main/java/shop/shopping/basket/BasketItem.java:11-28, services/shopping/src/main/java/shop/shopping/basket/BasketEditor.java:43-50 -->

**Selection** — which rows the customer has ticked. Selection is state, not history: it produces no fact, and
it is what the price is computed over.

<!-- evidence: services/shopping/src/main/java/shop/shopping/basket/BasketSelection.java:5-11, services/shopping/src/main/java/shop/shopping/basket/BasketEditor.java:78-87 -->

**Active / archived** — `active` means the basket is still editable. `archived` is the terminal state a
completed checkout leaves behind: the `ordered` transition of the checkout archives the basket through the
`order` package's port, and that is the only path to `archived`.

<!-- evidence: services/shopping/src/main/java/shop/shopping/basket/BasketState.java:3-6, services/shopping/src/main/java/shop/shopping/basket/BasketArchiveService.java:22-30 -->

### 2.2 The money

**Amount** — an integer count of units one digit finer than the currency's minor unit. For PLN, one unit is
a tenth of a grosz, so `99,89 zł` is `99890`. The extra digit exists so a discount can be computed without
losing precision; nothing is rounded until an amount leaves the service.

<!-- evidence: services/shopping/src/main/java/shop/shopping/money/Money.java:40-42 -->

**Charge and discount** — a charge adds to what the customer pays; a discount is a positive amount reported
beside the price and subtracted in the total line. A discount is never a negative charge, and a percentage
never reaches the basket: the catalogue flattens it into an amount first.

<!-- evidence: services/shopping/src/main/java/shop/shopping/money/Money.java:11-14, services/shopping/src/main/java/shop/shopping/money/Money.java:20-26, docs/specs/basket/log.md:110 -->

**Rejected synonym:** *unit price* for the row's `lineTotal`. The row shows the price at its quantity, which
is what the customer sees in a basket; the unit price is a field of the row but not the line's headline
amount.

<!-- evidence: services/shopping/src/main/java/shop/shopping/basket/BasketContent.java:72-75, docs/specs/basket/log.md:85 -->

### 2.3 The price breakdown

**Product value** — the sum of the line totals of the counted rows. **Counted** means selected and not
unavailable.

**Discount value** — the sum of the counted rows' discounts, reported beside the product value.

**Delivery** — one rate per seller shipment that holds at least one counted row, zero on the SMART channel.
There is no free-delivery threshold: the only thing that makes delivery free is how the customer arrived.

**Total with delivery** — product value plus delivery. It is the number the basket is worth.

<!-- evidence: services/shopping/src/main/java/shop/shopping/basket/BasketPriceCalculation.java:18-43, services/shopping/src/main/java/shop/shopping/money/Totals.java:5-16, docs/specs/basket/log.md:103 -->

### 2.4 The availability of an offer

**Availability** — what the basket is allowed to say about one offer, decided from one observation and never
from the row's history:

| Status | Meaning | Blocks a handover |
|---|---|---|
| `available` | the offer is on sale and the stock read answered with units left, or did not answer at all | no |
| `outOfStock` | the offer is on sale and the stock read answered with none left | yes |
| `unavailable` | the offer was removed, or the read failed | yes |

**Stale** — the row shows what it last knew rather than what a fresh read says. Stale is not a fourth
status: it is a flag beside one of the three.

<!-- evidence: services/shopping/src/main/java/shop/shopping/offer/Availability.java:5-23, services/shopping/src/main/java/shop/shopping/offer/Availability.java:45-48, docs/specs/basket/log.md:103 -->

**Rejected reading:** *out of stock is non-blocking.* The board said so and the transcript implied a longer
delivery instead; the operator decided the opposite, because a basket that hands over something nobody can
sell creates a problem in checkout. A customer who wants to buy the rest unticks the row.

<!-- evidence: docs/specs/basket/log.md:103 -->

### 2.5 The delivery estimate

**Estimate** — the day one seller shipment would arrive, computed from the confirmation instant, the warehouse's
cut-off for the lane, the lane's transit days and the working calendar the configuration states. One shipment,
one answer, and no basket-level date: the page renders one per shipment and a customer reads the day of the
shipment it belongs to. It commits to a day, not to a delivery — a promise a carrier guarantees is a later kind
of statement, and this service does not make it.

<!-- evidence: services/shopping/src/main/java/shop/shopping/delivery/DeliveryEstimate.java:18-26, services/shopping/src/main/java/shop/shopping/handover/ShipmentEstimate.java:11-18, services/shopping/src/main/java/shop/shopping/basket/ShipmentEstimates.java:33-43 -->

**Dispatch day** — the day the warehouse hands over. The confirmation's own day when it is a working day and the
instant is before the lane's cut-off, otherwise the next working day. It counts as day zero: the walk to the
customer starts the day after it.

<!-- evidence: services/shopping/src/main/java/shop/shopping/delivery/DeliveryEstimate.java:49-69 -->

**Reason** (of an absent date) — one of exactly five, and the whole of what a missing day may say:
`OUT_OF_STOCK` and `UNAVAILABLE` belong to a line that blocked the shipment; `CUSTOM_ORDER`, `NO_LEG_DATA` and
`NO_CUTOFF_CONFIGURED` belong to the shipment as a whole. A reason never appears beside a date.

<!-- evidence: services/shopping/src/main/java/shop/shopping/delivery/EstimateReason.java:5-15, services/shopping/src/main/java/shop/shopping/delivery/QuotedEta.java:10-18 -->

**Working day** — a date that is neither one of the configured weekend days nor one of the configured holidays,
both read from the same configuration the numbers come from. The calendar the answer names (`PL-2026w48`) is that
projection's own week numbering, and it is deliberately not ISO-8601.

<!-- evidence: services/shopping/src/main/java/shop/shopping/delivery/WorkingCalendar.java:17-20, services/shopping/src/main/java/shop/shopping/delivery/DeliveryEstimate.java:12, services/shopping/src/main/java/shop/shopping/delivery/DeliveryEstimate.java:94-98 -->

**Rejected reading:** *the estimate is a configured range* — a span of days counted from the moment of the read and
supplied as deployment configuration, on a top-level basket field. It cannot answer a per-shipment question, it
states a number nobody computed, and it turned a date the calendar decides into a constant. It was retired with
the release that introduced the calculation, and no page of this guide states it any more.

<!-- evidence: docs/specs/browsing-delivery/07-delivery-estimate.md:1-22, docs/specs/browsing-delivery/13-slice-integration-refactor.md:10-16 -->

### 2.6 The handover

**Handover** — the selection as it crosses to checkout: the rows, their sellers and quantities, the
availability each carried, the four totals, and the identity that makes a repeat of unchanged content the
same handover.

**Revision** — the counter of what the customer can see, and half of the handover's identity. A repeated
handover of unchanged content keeps the revision it had.

**Content digest** — the identity of a handover, computed over the rows and the totals. The estimate is
excluded on purpose: it is derived from the clock, and a handover that changed identity at midnight would be
a new handover of an untouched basket.

<!-- evidence: services/shopping/src/main/java/shop/shopping/handover/Handover.java:65-74, services/shopping/src/main/java/shop/shopping/handover/HandoverAnswer.java:9-17, docs/specs/basket/log.md:121 -->

### 2.7 The catalogue, and the two stand-ins that answer it

**Offer** — what the catalogue sells: an identity, a seller, a title, one picture, a list price, a current price, a
discounted amount, an availability and the fulfilment that names its warehouse. The basket stores a row's
last-known copy and never turns a list price into a charge.

**Provider** — the system the three read routes and the checkout's re-pricing read: the category listing, the
query answer, one offer page's content and the delivery-time configuration the estimate is walked with. In this
deployment it is **simulated** — one container serving the documents the contracts pin — so it is a contract to
satisfy, not a catalogue this service owns.

**Fixture** — the second stand-in, inside the basket slice: the offer read the basket prices with, seeded from
deployment configuration, whose stock answers are a per-offer queue. It is not a catalogue either, and it is the
one read of this context the provider does not answer — so a basket and a checkout can state two prices for one
offer, and the seed is the one an operator aligns.

**Result set** — one listing or one query answer: the total, the page and its size, the facet counts, the facets
the customer applied and the rows of this page. Both list surfaces answer the same object, which is why a second
view per route would be a defect.

**Quoted ETA** — the delivery sentence one page shows: the day, the cut-off printed beside it, what delivery costs
and the condition that made it free — or no sentence at all and the reason there is none.

**Probe parameter** — a request value that exists for the contract and not for the customer: `confirm_at` names
the instant a page quotes with, and it is honoured only while the deployment states that a caller may name one.

<!-- evidence: services/shopping/src/main/java/shop/shopping/browsing/EstimateProbe.java:14-20, services/shopping/src/main/java/shop/shopping/basket/BasketConfiguration.java:37-40, services/shopping/src/main/java/shop/shopping/browsing/ResultSet.java:6-17, services/shopping/src/main/java/shop/shopping/delivery/QuotedEta.java:10-18, services/shopping/src/main/java/shop/shopping/browsing/EstimateProbe.java:8 -->

### 2.8 The checkout

**Checkout** (also *checkout process*) — one customer's purchase-in-progress for one basket: the accepted
handover, the delivery choice, the recipient, and the order once it exists. It is keyed by its basket, and a
basket has one checkout, ever. Its state set is closed — `open`, `confirmed`, `ordered` — and only a definite
fulfilment refusal walks it back, from `confirmed` to `open`.

<!-- evidence: services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessEditor.java:14-15, services/shopping/src/main/java/shop/shopping/checkout/CheckoutState.java:3-7 -->

**Delivery method** — one configured way of getting the goods to the customer, with a code, a name, a kind
(`point` or `address`), a **charge**, an optional **struck list price**, a promise and the content facts it
cannot carry. The shipped catalogue holds two entries, and the four rows of the reference screen are its
prototype, not its configuration.

<!-- evidence: services/shopping/src/main/resources/application.yml:49-74, services/shopping/src/main/java/shop/shopping/checkout/ConfiguredDeliveryMethods.java:9 -->

**Delivery choice** — the one method the customer picked, with its destination: a point id for a point method,
the recipient's address for an address method. Its charge **replaces** the handover's delivery rate rather
than being added to it, and the movement is reported as a difference.

<!-- evidence: services/shopping/src/main/java/shop/shopping/delivery/DeliveryChoice.java:9, services/shopping/src/main/java/shop/shopping/checkout/CheckoutRepricing.java:21-29 -->

**Recipient** — the consignee: a name, a phone and an address of four components, plus an invoice block (a
flag, a company name and a tax id). It belongs to the checkout, is kept when a newer handover re-prices the
same checkout, and is reused on the customer's next visit. No tax-id check, no VAT and no invoice document
exists in this increment.

<!-- evidence: services/shopping/src/main/java/shop/shopping/customer/Recipient.java:9, docs/specs/checkout/log.md:18 -->

**Prefill** — the recipient the checkout answers before the customer saved one: their last used recipient, and
only when that store is empty what the CRM still knows. A prefill is a form, not a saved fact — it is never
stored, and the guard judges what the checkout **holds**.

<!-- evidence: services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:197-221, services/shopping/src/main/java/shop/shopping/customer/RecipientPrefill.java:5 -->

**Re-pricing and difference** — the checkout re-reads every selected offer and answers the price now against
the price the basket showed, then three movements: product value, delivery and total, each `same`, `cheaper` or
`dearer`. A price that moved is reported, never a reason to refuse the read; the confirmation is where a
moved total becomes a refusal.

<!-- evidence: services/shopping/src/main/java/shop/shopping/checkout/CheckoutRepricing.java:21-29, services/shopping/src/main/java/shop/shopping/checkout/Difference.java:8 -->

**Guard** — the five conditions the purchase must satisfy, judged together and reported together: a delivery
chosen, that delivery feasible for the content, a complete recipient, complete invoicing data when an invoice
is wanted, and an order line whose offer details were readable. A refusal names the conditions and the blank
components; the verdict is never stored.

<!-- evidence: services/shopping/src/main/java/shop/shopping/checkout/CheckoutGuard.java:33-53, services/shopping/src/main/java/shop/shopping/checkout/GuardReason.java:7-15 -->

**Confirmed** — the state in which the order is frozen and fulfilment has not answered yet: the order body,
its identity and the instant are stored, the amount the payment confirmed is stored, and a retry re-sends the
same order. **Ordered** — the state in which fulfilment accepted it; the terminal state.

<!-- evidence: services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessEditor.java:71-96, docs/specs/checkout/11-checkout-http-api.md:236-240 -->

**Order** — the immutable content of the purchase in fulfilment's shape: the lines with their product numbers
and names, the delivery, the payment method, the invoicing block and the instant. It carries no money.
**Order hash** — its identity, `sha256:` over the content and the instant, minted once and stored, which is
what makes a retry the same order to fulfilment.

<!-- evidence: services/shopping/src/main/java/shop/shopping/order/Order.java:20, services/shopping/src/main/java/shop/shopping/checkout/OrderComposition.java:18 -->

**Payment confirmation** — what the payment service states about one checkout: an identity, a method and an
amount. The checkout compares the amount with its own total in fine units, exactly, and carries only the
method into the order. There is no provider in this increment — a fake answers the port.

<!-- evidence: services/shopping/src/main/java/shop/shopping/payment/PaymentConfirmation.java:7, services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:344-356 -->

**Rejected reading:** *the order number is the checkout's identity.* The confirmation screen shows `checkoutId`,
which is minted once for the handover and stable across revisions, but the identity of the **order** is the
`orderHash`; two checkouts could not share one, and one checkout cannot hold two orders.

<!-- evidence: services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcess.java:11-23, services/shopping/src/main/java/shop/shopping/checkout/CheckoutView.java:90-91 -->

