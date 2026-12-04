## 3 Business rules

Twenty-three rules, each with the four parts an auditor needs: what goes in, what comes out, what configures it
and what the service reads to decide. Twelve belong to the basket, eight to the checkout and three to the reading
a customer does before anything is bought. Where the code states a rule but the business meaning behind it is
absent from the repository, the entry says so instead of inventing one.

### 3.1 A customer always has exactly one active basket

**Inputs** — the customer identity from the token; nothing from the client.
**Output** — the customer's active basket, created empty in the deployment's currency when none exists; the
list route therefore never answers an empty list.
**Configuration** — `basket.currency` decides the currency a new basket is opened in; nothing else.
**Internal data fetched** — `basket` by `customer_id` and `active` through `BasketRepository.findActiveFor`;
a refused creation is resolved by re-reading the winner of the race.

The uniqueness is the schema's promise, not the code's: a partial unique index on the customer column
restricted to active rows. That is what makes two concurrent first requests end with one basket instead of
two.

<!-- evidence: services/shopping/src/main/java/shop/shopping/basket/BasketService.java:74-84, services/shopping/src/main/java/shop/shopping/basket/BasketService.java:358-370, services/shopping/src/main/resources/db/changelog/0001-basket.yaml:41-47 -->

### 3.2 A basket holds one currency, and offers in another are refused

**Inputs** — the offer as the catalogue answered it, with its currency.
**Output** — the row is accepted, or the command is refused with `CURRENCY_MISMATCH`; nothing is converted,
because no rate exists in the service.
**Configuration** — `basket.currency`, normalised to its canonical upper case when the bean is created, so
`pln` and `PLN` are one currency. A code ISO-4217 does not know stops the process at start.
**Internal data fetched** — nothing; the decision compares the offer's currency with the basket's own.

<!-- evidence: services/shopping/src/main/java/shop/shopping/basket/BasketEditor.java:300-304, services/shopping/src/main/java/shop/shopping/basket/BasketConfiguration.java:52-63 -->

### 3.3 A quantity is at least one; removal is a different command

**Inputs** — the absolute quantity the client states, or `null` on the removal route.
**Output** — the row holds that number of units; a number below one is refused with `QUANTITY_NOT_POSITIVE`,
and a removal that carries a number at all is refused as a malformed body.
**Configuration** — none.
**Internal data fetched** — the row being changed, from the basket document.

The two commands are separate on purpose: the route that carries an offer only ever sets an absolute
quantity, and the route that carries none is the only one that removes. A relative change would double a
basket when a client retries; a removal that quietly ignored a quantity would remove what the client meant to
keep.

<!-- evidence: services/shopping/src/main/java/shop/shopping/basket/BasketEditor.java:82-95, services/shopping/src/main/java/shop/shopping/basket/BasketItemsController.java:58-85 -->

### 3.4 A repeated add merges into the row and selects it

**Inputs** — an offer the basket does or does not already hold, and a quantity.
**Output** — one row per offer. A second add of the same offer adds its quantity to the row and leaves the
seller, the availability and the last-known description untouched; a new row is selected.
**Configuration** — none.
**Internal data fetched** — the current basket document; for an offer the basket does not hold, one read of
that offer through the offer port, which is refused with `404` when the catalogue no longer has it and with
`503` when the read failed and there is no snapshot to describe a row with.

<!-- evidence: services/shopping/src/main/java/shop/shopping/basket/BasketEditor.java:65-80, services/shopping/src/main/java/shop/shopping/basket/BasketEditor.java:212-218, services/shopping/src/main/java/shop/shopping/basket/BasketService.java:320-346 -->

### 3.5 The quantity of an unavailable row cannot change; an out-of-stock row may

**Inputs** — a quantity command and the row's availability as last decided.
**Output** — `422 OFFER_UNAVAILABLE` on a row that is `unavailable`, because the basket cannot promise a
price it could not read; the same command on an `outOfStock` row succeeds, because its price is real and the
handover is where the blockage belongs.
**Configuration** — none.
**Internal data fetched** — the row and its availability, from the basket document.

One deliberate exception: a repeated *add* of an unavailable row still merges its quantity. The customer
asked for more units of something already in the basket, and the row stays blocked and excluded either way.

<!-- evidence: services/shopping/src/main/java/shop/shopping/basket/BasketEditor.java:82-95, services/shopping/src/main/java/shop/shopping/basket/BasketEditor.java:312-316, docs/specs/basket/log.md:122 -->

### 3.6 The selection decides what is priced

**Inputs** — each row's selected flag, quantity, current price, discount; the customer's channel.
**Output** — four amounts: product value, discount value, delivery, total with delivery. An `unavailable`
row is excluded from every sum even while selected; an `outOfStock` row is counted while selected; a
deselected row counts for nothing.
**Configuration** — `basket.delivery.rate` and `basket.delivery.freeWhenSmart`; no percentage, no rounding
rule and no discount policy exists in the basket.
**Internal data fetched** — the basket document only. The catalogue's price is what the row stores as
last-known; the calculation re-derives nothing.

<!-- evidence: services/shopping/src/main/java/shop/shopping/basket/BasketPriceCalculation.java:47-74, services/shopping/src/main/java/shop/shopping/basket/BasketPriceCalculation.java:12-35 -->

### 3.7 Delivery is charged per seller shipment, and is free on the SMART channel

**Inputs** — the counted rows, grouped by seller; the caller's channel claim.
**Output** — one rate per seller shipment that holds at least one counted row, so a multi-seller selection
sums the rates; zero on the SMART channel; zero when nothing is counted.
**Configuration** — `basket.delivery.rate` (in the basket's currency) and `basket.delivery.freeWhenSmart`.
An absent block answers the two stated defaults — `9990` fine units and free on SMART — while a half-stated
block defaults key by key, never as a pair.
**Internal data fetched** — the basket document, grouped by the seller each row carries.

There is no free-delivery threshold and no per-unit delivery: one shipment costs the same whether it holds
one unit or a hundred, and the only thing that changes the price is how the customer arrived.

<!-- evidence: services/shopping/src/main/java/shop/shopping/delivery/DeliveryRates.java:8-31, services/shopping/src/main/java/shop/shopping/basket/BasketConfiguration.java:114-134, docs/specs/basket/log.md:103 -->

### 3.8 The basket publishes one computed delivery date per shipment, or a named non-answer

**Inputs** — the counted rows grouped by seller; the instant of the read, or the caller's `confirm_at` while the
deployment honours that probe; the warehouse the first counted row's offer names; the lane and destination zone
the delivery-time configuration states; every row's availability and the shipment's made-to-order flag.
**Output** — one dated answer per seller shipment, in the order the shipments are rendered: the quoted day, the
day the warehouse hands over, the lane's working days and the calendar walked. When there is no day the answer
names exactly one of five reasons — the line's `OUT_OF_STOCK` or `UNAVAILABLE`, or the shipment's
`CUSTOM_ORDER`, `NO_CUTOFF_CONFIGURED`, `NO_LEG_DATA`. There is no basket-level date, no latest day and no
window: two shipments are two answers.
**Configuration** — none of the numbers are this service's. The calendar, the cut-offs and the transit days come
from the provider's `delivery-time-configuration`, which is deployment data on the provider's side; the two
switches this service carries — the quantile and the horizon cap — are read as stated and applied to nothing.
**Internal data fetched** — the basket document, the offer read's `fulfilment` per shipment (its warehouse and
its made-to-order flag) and the one configuration document.

The checks run in one stated order, and the first that applies names the absence: a blocked line first, then the
made-to-order flag, then a warehouse with no cut-off, then a lane with no transit row. The cut-off is asked
before the lane because a shipment whose warehouse cannot dispatch at all is not a shipment whose lane is
unconfigured. A reason never shares an answer with a date.



### 3.9 A selection never exceeds the basket

**Inputs** — the scope the client names (one item, one seller's shipment, the whole basket) and the direction.
**Output** — the rows the scope covers switch on or off; a scope that names an offer the basket does not hold
is refused with `404 OFFER_NOT_FOUND`; a scope that covers nothing is a no-op rather than an error, because
an empty selection is a valid basket.
**Configuration** — none.
**Internal data fetched** — the basket document; the selection is stored on each row, never as a second list.

<!-- evidence: services/shopping/src/main/java/shop/shopping/basket/BasketEditor.java:121-141, services/shopping/src/main/java/shop/shopping/basket/BasketEditor.java:318-322 -->

### 3.10 A handover is refused when nothing is selected or a selected row is blocked

**Inputs** — the selected rows and the availability each carries.
**Output** — `422 NOTHING_SELECTED` for an empty selection; `422 BLOCKED_BY_ITEMS` with one reason per
blocking row (`offerId`, `status`, `stale`) when any selected row is `outOfStock` or `unavailable`. The
customer's remedy is to untick the blocking row, which is then the only thing not handed over.
**Configuration** — none.
**Internal data fetched** — the basket document. The decision table is element 06's and is consulted before
the handover, so a refused handover reaches no port and writes nothing.

<!-- evidence: services/shopping/src/main/java/shop/shopping/basket/BasketEditor.java:324-336, services/shopping/src/main/java/shop/shopping/basket/BasketService.java:224-229, docs/specs/basket/log.md:103 -->

### 3.11 A repeat of unchanged content is the same handover

**Inputs** — the selected rows, their quantities and prices, the four totals, and the instant the handover
is composed at.
**Output** — a handover identity, a revision and the totals. Content that already crossed at the same
revision is answered again with the same identity and the same instant, and nothing crosses a second time.
**Configuration** — none; the identity is versioned in the code, not configured.
**Internal data fetched** — the basket document, which stores the last handover's revision, digest, identity
and instant.

The estimate is excluded from the identity because it is derived from the clock; the channel is not, because
another channel moves the delivery rate, and therefore the totals.

<!-- evidence: services/shopping/src/main/java/shop/shopping/handover/Handover.java:120-151, services/shopping/src/main/java/shop/shopping/basket/BasketEditor.java:143-172, docs/specs/basket/log.md:121 -->

### 3.12 An offer's availability is decided from one observation, and a failed read greys the row

**Inputs** — one observation of one offer: its state, its stock answer, and when it was read.
**Output** — `available` when the offer is on sale with units left, or on sale while only its stock could not
be read; `outOfStock` when the stock answer is a count with nothing left, including a count below zero;
`unavailable` when the offer is known to be removed or when the read failed. A failed read inside a basket
render greys the row and keeps the last-known price, and it blocks the handover.
**Configuration** — none: the decision takes the observation and nothing else, so a previous `available` is
not consultable and cannot survive a failure.
**Internal data fetched** — nothing beyond the observation. The row's own read instant is the ordering key: an
observation older than the row's own read is discarded.

<!-- evidence: services/shopping/src/main/java/shop/shopping/basket/OfferAvailabilityDecision.java:29-56, services/shopping/src/main/java/shop/shopping/basket/BasketItem.java:91-108, docs/specs/basket/log.md:126 -->

The business meaning of a `stale available` row — the offer answered but its stock did not — is the one place
where the repository states a rule without stating its intent: element 06 records the outcome and the
specification does not say what a customer should be told. The outcome is implemented and observable; the
wording is the client's, and no material states it.

<!-- evidence: docs/specs/basket/06-offer-availability-decision.md:1-19 -->

### 3.13 A checkout carries one delivery, and the method's charge replaces the basket's rate

**Inputs** — the handover's rows and totals; the configured method the customer chose, with its destination.
**Output** — one delivery choice for the whole checkout, and four re-priced totals in which the chosen method's
charge **replaces** the handover's delivery; the difference between the two is reported, never silent.
**Configuration** — the method's charge and its optional struck list price, both configured per entry. Nothing
computes a discount: the strike is a stated amount, and `oszczędzasz` is its difference from the charge.
**Internal data fetched** — the checkout's own row and one batched offer read; the price charged is the one
copied at the choice, so a configuration change afterwards cannot move a total nobody re-chose.

<!-- evidence: docs/specs/checkout/log.md:28, services/shopping/src/main/java/shop/shopping/checkout/CheckoutRepricing.java:33-38, services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:248-267 -->

### 3.14 Only a configured method is offered, and only a feasible one may be chosen

**Inputs** — the configured catalogue; the checkout's content; the destination the customer named.
**Output** — every enabled method, in configured order, each `feasible` or excluded with one reason; a choice
of a code the catalogue does not carry is refused, and so is a choice whose destination is missing or of the
other kind.
**Configuration** — the entries themselves, and one optional exclusion per method code. A switched-off entry is
absent from the list and answered as unknown, never as a second kind of refusal.
**Internal data fetched** — nothing beyond the request: the policy is a total function over the catalogue, the
content and the destination, and it reads no price.

<!-- evidence: docs/specs/checkout/log.md:7, docs/specs/checkout/log.md:75, services/shopping/src/main/java/shop/shopping/checkout/DeliveryMethodsPolicy.java:18-26, services/shopping/src/main/java/shop/shopping/checkout/FixtureDeliveryMethodsPolicy.java:27-32 -->

The content half of that rule has no data behind it in this increment: no material states what makes content
ineligible, both configured entries declare an empty content list, and the exclusion is reachable only through
configuration. The rule is therefore decided in code and unproven in production — recorded as a gap in the
system documentation, not hidden here.

<!-- evidence: docs/specs/checkout/log.md:29, services/shopping/src/main/resources/application.yml:65-74 -->

### 3.15 The recipient is the checkout's own, and is reused on the next visit

**Inputs** — the name, the phone, the four address components and the invoice block, as the page sent them.
**Output** — the recipient the checkout now holds, replacing any earlier one whole; the customer's next
checkout answers the same recipient as a prefill.
**Configuration** — none. There is no NIP checksum, no VAT rule and no invoice document in this increment.
**Internal data fetched** — the checkout's row; on `ordered`, one row per customer in the last-recipient store;
the CRM is a best-effort contact write and a fallback source of the prefill, and never a veto.

<!-- evidence: services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:149-155, services/shopping/src/main/java/shop/shopping/checkout/LastRecipientStore.java:7-18, docs/specs/checkout/log.md:18 -->

### 3.16 Nothing crosses to fulfilment until every condition holds

**Inputs** — the checkout's state: the delivery choice, the policy's verdicts, the recipient, the invoicing
block and the re-priced lines.
**Output** — one verdict: allowed, or a refusal naming every unmet condition in a fixed order plus the blank
components as payload paths. Nothing is repaired on the way — no default method, no filled phone, no retried
read.
**Configuration** — none; the five conditions are code.
**Internal data fetched** — nothing: the decision is a total function of the state, it writes nothing and it
reads no clock, which is why the same state answers the same refusal every time.

<!-- evidence: services/shopping/src/main/java/shop/shopping/checkout/CheckoutGuard.java:14-36, services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:180-189 -->

### 3.17 Nobody confirms a number they never saw

**Inputs** — the revision the page was rendered from, and the total the re-pricing answers at confirm time.
**Output** — the confirmation either proceeds, or is refused because the checkout holds a newer revision, or is
refused with the three movements between the total the page showed and the total now.
**Configuration** — none.
**Internal data fetched** — the checkout's row and the offer read; the total the page showed is reconstructed
from the handover's product value and the frozen choice's price, because no column stores the rendered number.

<!-- evidence: services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:426-452, docs/specs/checkout/log.md:32 -->

### 3.18 The amount confirmed must equal the total, exactly

**Inputs** — the amount the payment service confirmed; the checkout's re-priced total.
**Output** — the confirmation is accepted when the two amounts are equal in the currency's fine unit, and
refused otherwise with both amounts named. No tolerance, no rounding, no conversion.
**Configuration** — none; the comparison is code and the currency is the handover's.
**Internal data fetched** — nothing. Only the method reaches the order, because fulfilment's payment carries a
method and no money.

<!-- evidence: services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:468-486, docs/specs/checkout/log.md:48 -->

### 3.19 One order per checkout, and it is never created twice

**Inputs** — the confirmation of a checkouts whose guard allowed it, with the payment confirmed.
**Output** — one immutable order, with an identity minted once from its content and the instant; `201` the
first time, and `200` with `duplicate: true` on a repeat, naming the same order. A repeat never creates a
second order and never calls fulfilment again once the order is accepted.
**Configuration** — none.
**Internal data fetched** — the frozen order the checkout stores, re-sent byte-identically on a retry; on a
definite refusal from fulfilment the freeze is released and nothing is re-sent.

<!-- evidence: services/shopping/src/main/java/shop/shopping/checkout/OrderComposition.java:22-40, services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:191-219, docs/specs/checkout/11-checkout-http-api.md:221-223 -->

### 3.20 An accepted order closes the basket and remembers the recipient

**Inputs** — fulfilment's acceptance of the order.
**Output** — the basket the order was composed from becomes `archived` and is no longer editable; the
customer's recipient is remembered for the next visit; the order is reported to the CRM. All three are part of
the same transition, and a repeat writes nothing.
**Configuration** — none.
**Internal data fetched** — the basket row and its summary, rewritten in the archive's transaction; the
checkout's own row.

<!-- evidence: services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:211-219, services/shopping/src/main/java/shop/shopping/basket/BasketArchiveService.java:35-48, docs/specs/checkout/log.md:41 -->

### 3.21 A listing and a query answer are one object, and a page past the end is refused

**Inputs** — the category or the query text; the page and page size; the sort key; every other query parameter as
a facet; the customer's authority.
**Output** — one result set: the total, the page size used, the page count derived from the two, the order
applied, the facet counts, the facets that were applied, the rows of this page and how many rows the page carries.
A page past the last one is `404 PAGE_OUT_OF_RANGE` with the page asked for and the count the set holds, never a
clamp to the last page; a query that matched nothing is `404 NO_RESULTS` carrying the applied facets, never an
empty list.
**Configuration** — the page size is the deployment's, seeded at 60, and a request may override it; nothing else.
The facet groups and their counts are the provider's, and this service recomputes none of them.
**Internal data fetched** — one provider read per answer. The page arithmetic, the sort fallback and the two
refusals are this service's; every number about the set is the provider's.

An unknown sort key is not an error: the answer falls back to `relevance` and says so in its state, because a
customer who names an order the page does not know still wants to see the offers.

<!-- evidence: services/shopping/src/main/java/shop/shopping/browsing/ResultSet.java:6-39, services/shopping/src/main/java/shop/shopping/browsing/ResultSetState.java:3-33, services/shopping/src/main/java/shop/shopping/browsing/SortKey.java:8-17 -->

### 3.22 The offer page answers content and delivery day in one request

**Inputs** — the offer number; the provider's offer document; the configuration its date is walked with; the
confirmation instant.
**Output** — the offer's identity, variants, price, availability and seller, plus the delivery sentence: the day,
the cut-off printed beside it, what delivery costs and the condition that made it free. An offer that cannot be
shipped is still a page: the sentence is absent with its reason, and the offer's own price stays. Only an offer
nobody sells is refused, as `404 OFFER_NOT_FOUND`.
**Configuration** — the delivery rate table and the SMART label, both shared with the basket, and the probe
switch that decides whether a caller may name the confirmation instant.
**Internal data fetched** — the offer read, the one configuration the day is walked with, and the offer's own
`fulfilment` block, which names the warehouse. No second call is made for the date: that is the defect the
single-request answer exists to prevent.

The channel that frees delivery is read from two different facts on two pages, and that is a real inconsistency
of this deployment: the offer page reads the offer's own `SMART` badge, the basket reads the token's `channel`
claim. A customer can therefore see delivery free in the basket and charged on the page.

<!-- evidence: services/shopping/src/main/java/shop/shopping/browsing/OfferView.java:27-66, services/shopping/src/main/java/shop/shopping/browsing/EtaView.java:11-39, services/shopping/src/main/java/shop/shopping/browsing/OfferView.java:115-122 -->

### 3.23 A catalogue read writes nothing

**Inputs** — the authority the token carries; the request's own words.
**Output** — a body, or one of the three named read refusals. No basket is created, no stock is reserved and no
observation is stored, so a read may be repeated as often as a page likes and leaves nothing behind.
**Configuration** — the provider's address and its four fault profiles; no read is cached and none is retried.
**Internal data fetched** — the provider's documents only; this service holds no catalogue, no facet and no
count of its own.

That is what makes the first add from a cold page two calls — the basket is created by `GET /baskets`, and the
add is the `PATCH` that follows it. The offer route never creates a basket implicitly.

<!-- evidence: services/shopping/src/main/java/shop/shopping/browsing/package-info.java:4-10, services/shopping/src/test/java/shop/shopping/browsing/BrowsingNoReservationTest.java:24-31, docs/specs/browsing-delivery/15-basket-handoff.md:11-28 -->


