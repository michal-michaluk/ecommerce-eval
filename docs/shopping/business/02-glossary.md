## 2 Glossary

One definition per term, in the sense this service uses it. Where the same word means something else in a
neighbouring system, the other meaning is recorded and rejected.

<!-- evidence: services/shopping/src/main/java/shop/shopping/money/Money.java:9-16 -->

### 2.1 The basket

**Basket** — one customer's editable collection of offers, quantities and a selection, in one currency,
belonging to exactly one customer. A customer has exactly one active basket in this increment; the plural
reading is deferred, though the schema keeps the archived ones.

<!-- evidence: services/shopping/src/main/java/shop/shopping/basket/BasketEditor.java:49-63, docs/specs/basket/log.md:112 -->

**Row** (also *item*) — one offer inside a basket, with a quantity of at least one, a selected flag, the
availability the service last decided, and the last-known description and prices. An offer appears at most
once in a basket: a repeated add merges into the existing row rather than creating a second one.

<!-- evidence: services/shopping/src/main/java/shop/shopping/basket/BasketItem.java:34-52, services/shopping/src/main/java/shop/shopping/basket/BasketEditor.java:65-80 -->

**Selection** — which rows the customer has ticked. Selection is state, not history: it produces no fact, and
it is what the price is computed over.

<!-- evidence: services/shopping/src/main/java/shop/shopping/basket/BasketSelection.java:5-20, services/shopping/src/main/java/shop/shopping/basket/BasketEditor.java:121-141 -->

**Active / archived** — `active` means the basket is still editable. `archived` is the terminal state a
completed checkout leaves behind: the `ordered` transition of the checkout archives the basket through the
`order` package's port, and that is the only path to `archived`.

<!-- evidence: services/shopping/src/main/java/shop/shopping/basket/BasketState.java:3-10, services/shopping/src/main/java/shop/shopping/basket/BasketArchiveService.java:10-22 -->

### 2.2 The money

**Amount** — an integer count of units one digit finer than the currency's minor unit. For PLN, one unit is
a tenth of a grosz, so `99,89 zł` is `99890`. The extra digit exists so a discount can be computed without
losing precision; nothing is rounded until an amount leaves the service.

<!-- evidence: services/shopping/src/main/java/shop/shopping/money/Money.java:9-16 -->

**Charge and discount** — a charge adds to what the customer pays; a discount is a positive amount reported
beside the price and subtracted in the total line. A discount is never a negative charge, and a percentage
never reaches the basket: the catalogue flattens it into an amount first.

<!-- evidence: services/shopping/src/main/java/shop/shopping/money/Money.java:32-46, docs/specs/basket/log.md:110 -->

**Rejected synonym:** *unit price* for the row's `lineTotal`. The row shows the price at its quantity, which
is what the customer sees in a basket; the unit price is a field of the row but not the line's headline
amount.

<!-- evidence: services/shopping/src/main/java/shop/shopping/basket/BasketContent.java:113-128, docs/specs/basket/log.md:85 -->

### 2.3 The price breakdown

**Product value** — the sum of the line totals of the counted rows. **Counted** means selected and not
unavailable.

**Discount value** — the sum of the counted rows' discounts, reported beside the product value.

**Delivery** — one rate per seller shipment that holds at least one counted row, zero on the SMART channel.
There is no free-delivery threshold: the only thing that makes delivery free is how the customer arrived.

**Total with delivery** — product value plus delivery. It is the number the basket is worth.

<!-- evidence: services/shopping/src/main/java/shop/shopping/basket/BasketPriceCalculation.java:47-74, services/shopping/src/main/java/shop/shopping/money/Totals.java:20-31, docs/specs/basket/log.md:103 -->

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

<!-- evidence: services/shopping/src/main/java/shop/shopping/offer/Availability.java:23-43, services/shopping/src/main/java/shop/shopping/offer/Availability.java:70-78, docs/specs/basket/log.md:103 -->

**Rejected reading:** *out of stock is non-blocking.* The board said so and the transcript implied a longer
delivery instead; the operator decided the opposite, because a basket that hands over something nobody can
sell creates a problem in checkout. A customer who wants to buy the rest unticks the row.

<!-- evidence: docs/specs/basket/log.md:103 -->

### 2.5 The delivery estimate

**Estimate** — one inclusive range of calendar days for the whole basket: today plus two days to today plus
four, counted in the `Europe/Warsaw` calendar and supplied as configuration. The basket publishes the latest
end across the seller shipments that answered a range.

**Unknown** — the named non-answer: no row that can be handed over, or no configured rule. The client hides
the line rather than guessing; an unknown estimate is never rendered as a range.

<!-- evidence: services/shopping/src/main/java/shop/shopping/delivery/Estimate.java:33-63, services/shopping/src/main/java/shop/shopping/basket/ShipmentEstimates.java:40-57, docs/specs/basket/log.md:106 -->

### 2.6 The handover

**Handover** — the selection as it crosses to checkout: the rows, their sellers and quantities, the
availability each carried, the four totals, and the identity that makes a repeat of unchanged content the
same handover.

**Revision** — the counter of what the customer can see, and half of the handover's identity. A repeated
handover of unchanged content keeps the revision it had.

**Content digest** — the identity of a handover, computed over the rows and the totals. The estimate is
excluded on purpose: it is derived from the clock, and a handover that changed identity at midnight would be
a new handover of an untouched basket.

<!-- evidence: services/shopping/src/main/java/shop/shopping/handover/Handover.java:120-151, services/shopping/src/main/java/shop/shopping/handover/HandoverAnswer.java:9-31, docs/specs/basket/log.md:121 -->

### 2.7 The catalogue stand-in

**Offer** — what the catalogue sells: an identity, a seller, a title, one picture, a list price, a current
price, a discounted amount and an availability. The basket stores a row's last-known copy and never turns a
list price into a charge.

**Fixture** — the stand-in that answers the offer read in this increment. It is seeded from deployment
configuration and it is not a catalogue: no search, no browsing, no reservation, and its stock answers are a
per-offer queue whose last entry repeats. It exists so the interface is exercisable before the browsing slice
lands, and the slice's own adapter will replace it without the wiring changing.

<!-- evidence: services/shopping/docs/offer-fixture.md:3-7, services/shopping/docs/offer-fixture.md:44-60, services/shopping/src/main/java/shop/shopping/basket/BasketConfiguration.java:65-83 -->

### 2.8 The checkout

**Checkout** (also *checkout process*) — one customer's purchase-in-progress for one basket: the accepted
handover, the delivery choice, the recipient, and the order once it exists. It is keyed by its basket, and a
basket has one checkout, ever. Its state set is closed — `open`, `confirmed`, `ordered` — and only a definite
fulfilment refusal walks it back, from `confirmed` to `open`.

<!-- evidence: services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessEditor.java:18-23, services/shopping/src/main/java/shop/shopping/checkout/CheckoutState.java:3-16 -->

**Delivery method** — one configured way of getting the goods to the customer, with a code, a name, a kind
(`point` or `address`), a **charge**, an optional **struck list price**, a promise and the content facts it
cannot carry. The shipped catalogue holds two entries, and the four rows of the reference screen are its
prototype, not its configuration.

<!-- evidence: services/shopping/src/main/resources/application.yml:49-74, services/shopping/src/main/java/shop/shopping/checkout/ConfiguredDeliveryMethods.java:9-19 -->

**Delivery choice** — the one method the customer picked, with its destination: a point id for a point method,
the recipient's address for an address method. Its charge **replaces** the handover's delivery rate rather
than being added to it, and the movement is reported as a difference.

<!-- evidence: services/shopping/src/main/java/shop/shopping/delivery/DeliveryChoice.java:9-23, services/shopping/src/main/java/shop/shopping/checkout/CheckoutRepricing.java:33-38 -->

**Recipient** — the consignee: a name, a phone and an address of four components, plus an invoice block (a
flag, a company name and a tax id). It belongs to the checkout, is kept when a newer handover re-prices the
same checkout, and is reused on the customer's next visit. No tax-id check, no VAT and no invoice document
exists in this increment.

<!-- evidence: services/shopping/src/main/java/shop/shopping/customer/Recipient.java:9-23, docs/specs/checkout/log.md:18 -->

**Prefill** — the recipient the checkout answers before the customer saved one: their last used recipient, and
only when that store is empty what the CRM still knows. A prefill is a form, not a saved fact — it is never
stored, and the guard judges what the checkout **holds**.

<!-- evidence: services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:297-321, services/shopping/src/main/java/shop/shopping/customer/RecipientPrefill.java:15-31 -->

**Re-pricing and difference** — the checkout re-reads every selected offer and answers the price now against
the price the basket showed, then three movements: product value, delivery and total, each `same`, `cheaper` or
`dearer`. A price that moved is reported, never a reason to refuse the read; the confirmation is where a
moved total becomes a refusal.

<!-- evidence: services/shopping/src/main/java/shop/shopping/checkout/CheckoutRepricing.java:15-44, services/shopping/src/main/java/shop/shopping/checkout/Difference.java:12-27 -->

**Guard** — the five conditions the purchase must satisfy, judged together and reported together: a delivery
chosen, that delivery feasible for the content, a complete recipient, complete invoicing data when an invoice
is wanted, and an order line whose offer details were readable. A refusal names the conditions and the blank
components; the verdict is never stored.

<!-- evidence: services/shopping/src/main/java/shop/shopping/checkout/CheckoutGuard.java:10-36, services/shopping/src/main/java/shop/shopping/checkout/GuardReason.java:20-32 -->

**Confirmed** — the state in which the order is frozen and fulfilment has not answered yet: the order body,
its identity and the instant are stored, the amount the payment confirmed is stored, and a retry re-sends the
same order. **Ordered** — the state in which fulfilment accepted it; the terminal state.

<!-- evidence: services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessEditor.java:130-177, docs/specs/checkout/11-checkout-http-api.md:236-240 -->

**Order** — the immutable content of the purchase in fulfilment's shape: the lines with their product numbers
and names, the delivery, the payment method, the invoicing block and the instant. It carries no money.
**Order hash** — its identity, `sha256:` over the content and the instant, minted once and stored, which is
what makes a retry the same order to fulfilment.

<!-- evidence: services/shopping/src/main/java/shop/shopping/order/Order.java:20-56, services/shopping/src/main/java/shop/shopping/checkout/OrderComposition.java:22-40 -->

**Payment confirmation** — what the payment service states about one checkout: an identity, a method and an
amount. The checkout compares the amount with its own total in fine units, exactly, and carries only the
method into the order. There is no provider in this increment — a fake answers the port.

<!-- evidence: services/shopping/src/main/java/shop/shopping/payment/PaymentConfirmation.java:7-23, services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:468-481 -->

**Rejected reading:** *the order number is the checkout's identity.* The confirmation screen shows `checkoutId`,
which is minted once for the handover and stable across revisions, but the identity of the **order** is the
`orderHash`; two checkouts could not share one, and one checkout cannot hold two orders.

<!-- evidence: services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcess.java:22-24, services/shopping/src/main/java/shop/shopping/checkout/CheckoutView.java:241-242 -->

