## 5 Business impact

What stops when this service stops, and for how long it may stay stopped, are the two questions a business
owner asks. The repository answers the first. It answers the second nowhere, and this chapter says so rather
than estimating.

<!-- evidence: services/shopping/k8s/base/deployment.yaml:8-8, services/shopping/src/main/resources/db/db.changelog.yaml:29-44 -->

### 5.1 What stops

| Function | What a customer loses | What survives |
|---|---|---|
| reading the catalogue | every listing, query answer and offer page, and therefore every route a customer takes before buying | nothing is lost — this service stores no catalogue |
| reading a basket | the basket page: content, totals, one estimate per shipment | nothing is lost — the document is in the database |
| adding, changing, removing, ticking | every basket edit, with a `5xx` or a connection error | the last stored basket |
| handing over to checkout | the transition into checkout | handovers already recorded; the basket stays active |
| reading and editing the checkout | the delivery choice and the recipient as one page | the stored checkout, and the recipient prefill for the next visit |
| confirming | the order — nothing crosses to fulfilment | a frozen order whose retry finishes the job, and everything the customer entered |
| the management surface | health, metrics, the environment view | — |

A basket is not a reservation, so a stopped service loses no stock and no promise: the offers are the
catalogue's and the customer's intent is stored, not held. The catalogue reads are the cheapest loss and the
largest in surface: a customer who cannot read an offer cannot start a purchase at all, and nothing in this
service has a copy to fall back on.

<!-- evidence: services/shopping/src/main/java/shop/shopping/basket/BasketService.java:74-167, services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:171-219 -->

### 5.2 How long it may stay stopped

**GAP-B1 — No MTPD, RTO or RPO exists.** No material states a maximum tolerable period of disruption, a
recovery-time objective or a recovery-point objective for this service, and the deployment declares one
replica, so a pod restart is the whole of the availability story. Both specifications record that no volume,
latency or availability number exists in any source, and this chapter will not invent one. Closing it means
the business owner stating the three numbers; the technical half — what a restart costs — is in §5.3 and in
the operations manual.

<!-- evidence: docs/specs/basket/index.md:8, docs/specs/checkout/index.md:8, services/shopping/k8s/base/deployment.yaml:7-25 -->

### 5.3 What a restart costs, in business terms

- **Stored baskets and checkouts survive.** Each aggregate is one document per row, written before anything is
  published, so a restarted pod reads the same content, quantities, selection, delivery choice, recipient and
  the frozen order's identity.
- **A derived availability is re-decided.** The fixture that answers offer reads keeps its stock queue in the
  process, so after a restart a row that had gone out of stock can come back as available until the catalogue
  is asked again. The basket specification records this as the limit of what the restart row claims.
- **A confirm in flight is retried, not lost.** The order is stored before fulfilment is called, so a restart
  between the two leaves a checkout that answers `503` until its retry re-sends the same order. The customer
  sees an error and a retry that works, not a purchase that vanished.

<!-- evidence: docs/specs/checkout/prove-of-done.md:63, services/shopping/docs/offer-fixture.md:100-110, services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:191-209 -->

### 5.4 The two business rules that are fraud decisions

An offer that cannot be read makes its row unavailable and blocks the handover, instead of letting the
customer buy at a stale price. And the amount the payment service confirms must equal the checkout's total in
the smallest unit the currency carries — no tolerance and no rounding — so a confirmation of another amount
is refused rather than absorbed. Both are deliberate decisions with a cost: a catalogue outage blocks checkout
for the affected customers, and a payment service that confirms in whole groszy would refuse every order until
it was fixed. A business owner who disagrees is disagreeing with a recorded decision, not with the code.

<!-- evidence: docs/specs/basket/log.md:103, docs/specs/basket/log.md:113, docs/specs/checkout/log.md:48 -->

### 5.5 What the customer is promised, and what is not

The promise is narrow and it holds: every confirmed checkout produces **one** order accepted by fulfilment,
and a repeat of the confirmation answers that same order rather than a second one. What the customer is not
promised is anything about time or about stock — no latency target, no reservation, and no delivery guarantee
beyond the estimate the basket shows.

<!-- evidence: docs/specs/checkout/index.md:3-8, services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:171-178 -->
