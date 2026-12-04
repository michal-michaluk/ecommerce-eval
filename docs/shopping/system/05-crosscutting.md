## 5 Cross-cutting rules

Seven rules apply to more than one operation. They are collected here once, because a reader who meets
them per operation would conclude they are seven decisions instead of one policy each.

### 5.1 Identity is the token's subject, and ownership is checked on the one path a request takes

The customer is the token's subject; the service never reads a customer identity from a body, a query
parameter or a header. Every route takes that identity as one value — the subject plus the channel claim on
the basket side, the subject alone on the checkout side — and loads the aggregate through the check that
answers somebody else's aggregate exactly as one that does not exist. A stranger's id is a `404`, never a
`403`: a `403` would confirm that the id exists.

<!-- evidence: services/shopping/src/main/java/shop/shopping/customer/Caller.java:5-18, services/shopping/src/main/java/shop/shopping/basket/BasketService.java:228-234, services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:379-383 -->

The channel claim is the one place where an unrecognised value is not an error: only the literal `smart`
(in any case) makes the caller a SMART customer, and an absent, misspelled or unknown claim is the
default arrival. That is deliberate — a claim the identity provider does not know must not fail a
customer's read.

<!-- evidence: services/shopping/src/main/java/shop/shopping/customer/Caller.java:7-9, services/shopping/src/main/java/shop/shopping/customer/Caller.java:16-18 -->

### 5.2 One write behind a read, and one read that writes nothing

The basket's list route is the first of two recorded deviations from the service's own HTTP doctrine:
**`GET /baskets` creates the basket the customer does not have.** A customer always owns one active basket, so asking for the
list must return one; the creation is refused by a partial unique index when two requests race, and the
loser re-reads the winner's basket. The checkout answers the opposite way on purpose — its read is a
read-only transaction that stores nothing, because a checkout exists only once a handover has arrived
(D29, D42, D44; checkout RULE-2).

<!-- evidence: docs/specs/basket/log.md:112, services/shopping/src/main/java/shop/shopping/basket/BasketService.java:214-226, services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:66-69 -->

The second is the pull: every basket route that answers content re-reads the offers first. Without it a row's
availability could not move between two commands, because the event transport is deferred; with it, a
rendered `readAt` makes a fresh read a write even when nothing about the row changed, so two concurrent answers for one basket can
lose the optimistic lock and report `409` — to a `GET` as much as to a `PATCH` (D62, D66). The checkout's
read re-prices on every answer too, but it re-prices from the read's own snapshot and stores nothing, so a
`409` cannot reach `GET /checkouts/{basketId}`.

<!-- evidence: docs/specs/basket/log.md:132, docs/specs/basket/log.md:135, services/shopping/src/main/java/shop/shopping/basket/BasketService.java:165-175, services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:158-163 -->

Neither deviation is silent. The basket's create path is the one place in the service without an ambient
transaction, precisely so that the refused attempt does not poison the transaction that re-reads the
winner; the pull path is one method every answering route calls, so no route can forget it.

<!-- evidence: services/shopping/src/main/java/shop/shopping/basket/BasketService.java:50-54, services/shopping/src/main/java/shop/shopping/basket/BasketService.java:165-175 -->

### 5.3 Concurrency is optimistic, at the row

Both aggregates carry a JPA `@Version`, so a write composed from a stale read fails instead of overwriting a
newer one. The failure is translated into one code (`CONCURRENT_MODIFICATION`) and one status (`409`), and it
is the only failure the service asks the client to retry. On the checkout the same mechanism is what makes
two parallel confirmations produce one order: the loser answers `409` and fulfilment holds one order.

<!-- evidence: services/shopping/src/main/java/shop/shopping/basket/DocumentBasketRepository.java:115-116, services/shopping/src/main/java/shop/shopping/checkout/DocumentCheckoutProcessRepository.java:108-109, services/shopping/src/main/java/shop/shopping/BasketErrorAdvice.java:41-60 -->

### 5.4 Money is an integer, and rounding happens once

Every amount is a `long` in units one digit finer than the currency's minor unit — for PLN, a tenth of a
grosz — so `99,89 zł` is `99890`. Nothing rounds until an amount leaves the service, and then exactly one
half-up step does it. A negative amount, a discount added to a charge and an amount the currency's scale
cannot hold are all refusals, not clampings. The same rule holds on the wire in all three slices, including
the checkout's `difference`, whose sign is carried by a `direction` because an amount is never negative, and the
offer page's delivery cost, which is the one place an amount is printed as text (`"9,99"`) beside its currency.

<!-- evidence: services/shopping/src/main/java/shop/shopping/money/Money.java:75-78, services/shopping/src/main/java/shop/shopping/money/Money.java:20-26, services/shopping/src/main/java/shop/shopping/error/ShoppingException.java:10, services/shopping/src/main/java/shop/shopping/checkout/CheckoutView.java:32-48, services/shopping/src/main/java/shop/shopping/browsing/EtaView.java:28-33 -->

A basket holds exactly one currency, decided by the deployment when the basket is opened, and an offer
priced in another currency is refused rather than converted: no rate exists anywhere in the service. The
checkout inherits that currency from the handover and converts nothing either — a price quoted in another
currency leaves the line `stale` with the handover's price kept.

<!-- evidence: services/shopping/src/main/java/shop/shopping/basket/BasketConfiguration.java:27-30, services/shopping/src/main/resources/application.yml:28-32, services/shopping/src/main/java/shop/shopping/checkout/CheckoutRepricing.java:21-29 -->

### 5.5 Time is a dependency, and the estimate's zone is configuration

Nothing in any domain reads the clock directly. The handover's instant is passed in from a service that owns a
`Clock` bean, the checkout's `placedAt` is minted from the same bean once and never recomputed, the token cache
counts its lifetime from it too, and the offer page hands the estimate an instant instead of letting it ask for
one — which is what makes a handover's identity, a replayed order and a quoted day reproducible in a test. The
delivery estimate is the one place a date is derived, it walks working days in the configuration's own zone
rather than the host's, and the zone is configuration rather than a constant.

The instant a page quotes with has one exception, and it exists for the contract, not for the customer:
`confirm_at` is honoured while the deployment states that a caller may name one, and the shipped configuration
does not state it. A deployment that turns it on has published the clock.

<!-- evidence: services/shopping/src/main/java/shop/shopping/AppConfiguration.java:32-35, services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:109-116, services/shopping/src/main/java/shop/shopping/delivery/DeliveryEstimate.java:10, services/shopping/src/main/java/shop/shopping/browsing/EstimateProbe.java:14-20, services/shopping/src/main/resources/application.yml:104-109 -->

### 5.6 The guarded action runs in one transaction, in one order, and freezes at one point

The confirm is the only command that creates an order, and its order is the contract: ownership and state,
then the revision, then the re-pricing against the total the page showed, then the guard, then the payment
confirmation, and only then the composition, the answer and the archive. The **freeze point is the payment
confirmation**: a refusal before it leaves the checkout `open` with everything the customer entered, and a
refusal after it is split by what fulfilment's answer proves — a definite `4xx` releases the checkout to
`open`, an unknown outcome leaves it `confirmed` with the order frozen (D27, D38, element 11 §4).

<!-- evidence: services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:37-39, services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessEditor.java:71-84, services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:139-147 -->

### 5.7 A refusal is raised or answered, never invented

Most refusals leave as one exception and are rendered once, by the single advice that owns the wire. Three
checkout answers are deliberately outside that path, because the one transaction already committed them and
no exception can carry a committed fact: `422 CHECKOUT_NOT_READY` is rendered from the guard's verdict, and
`502 FULFILMENT_REFUSED` / `503 FULFILMENT_UNAVAILABLE` from the outcome the confirm returned. The
vocabulary is still one — the same code names the same fact whether it was raised or answered.

<!-- evidence: services/shopping/src/main/java/shop/shopping/BasketErrorAdvice.java:28-29, services/shopping/src/main/java/shop/shopping/checkout/CheckoutController.java:85-105, services/shopping/src/main/java/shop/shopping/checkout/CheckoutController.java:107-132 -->
