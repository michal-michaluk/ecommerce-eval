## 6 Gaps

Questions this guide raises and the repository does not answer. Each is a request to the business owner,
not a recommendation to the builder.

**GAP-B1 — No criticality numbers.** No MTPD, RTO or RPO exists anywhere for this service; see §5.2. Closing
it needs three numbers from the owner and nothing from the code.

**GAP-B2 — No target for any value hypothesis.** Each specification states its value rows — for the catalogue a
computed date instead of a configured range, every absent date naming a reason, and one read painting the page;
for the basket the share reaching checkout, the share of handovers whose price moved and the estimate's
coverage; for the checkout
the share of opened checkouts that reach `ordered`, the share refused by the guard on the first attempt, the
share where re-pricing reported a difference, the share of orders accepted on the first `POST`, and the median
time from checkout to order — each with the baseline marked absent, because no material carries a conversion,
volume or latency figure — the newest specification says it in one line: "no number is asserted". Every target in those tables is a hypothesis, and none of them is monitored by
anything in this repository.

<!-- evidence: docs/specs/basket/index.md:173, docs/specs/checkout/index.md:201-211, docs/specs/browsing-delivery/spec.md:321-324 -->

**GAP-B3 — Nothing states which content may travel by which delivery method.** The policy can exclude a method
for a content fact, and no material says what such a fact is: both configured methods declare none, so with the
shipped configuration every method can carry every content, and the rule "a pickup point cannot take a washing
machine" is a decision table with no data. Closing it needs size, weight or category facts from the catalogue
and an owner who states which method carries which.

<!-- evidence: docs/specs/checkout/log.md:29, services/shopping/src/main/resources/application.yml:65-74 -->

**GAP-B4 — No statement of what a customer is told about a stale row.** The availability decision produces
`available` with `stale`, and element 06 records the outcome; no material states the wording or whether the
customer may still check out with such a row. The service allows it — only `outOfStock` and `unavailable`
block — and the client's text is nowhere in this repository.

<!-- evidence: docs/specs/basket/log.md:126, services/shopping/src/main/java/shop/shopping/offer/Availability.java:70-78 -->

**GAP-B5 — No owner of the vocabulary itself.** Each specification normalised the board's wording once —
`added to basket`, not *added from basket*; `discounts`, not *dyscounts* — and recorded that nothing may
re-derive a vocabulary from an image. Who owns the next word that arrives from a design is not recorded, and a
second re-derivation is exactly what that decision was written to prevent.

<!-- evidence: docs/specs/basket/log.md:87, docs/specs/basket/log.md:88 -->

**GAP-B6 — The price-rise notice is proven, the price-drop notice is not.** The confirmation page tells the
customer which way a price moved, with one sentence for a rise and another for a drop. Only the rise was ever
observed: the acceptance run produced a rise on the wire and had no way to produce a drop, so the drop
sentence is specified and never rendered. Closing it needs a deployment or a prototype state that moves a
price down.

<!-- evidence: docs/specs/checkout/prove-of-done.md:81, docs/specs/checkout/log.md:53 -->

**GAP-B7 — No statement of what happens to an order that fulfilment holds and this service does not.**
Fulfilment is called after the order is stored, so the recoverable direction is the retry. The other — an
order accepted by fulfilment whose answer never arrived, followed by a checkout that was released and edited
— has no reconciliation report and no business procedure. Closing it needs someone to state who looks, how
often, and against which list.

<!-- evidence: services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:191-229, docs/specs/checkout/log.md:58 -->
