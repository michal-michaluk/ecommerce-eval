## 6 Failure modes

One failure at a time: what an operator sees, what it means, and what to do. There is no alert for any of
these — the signal column is what a person can see, not what a page says.

<!-- evidence: services/shopping/k8s/base/deployment.yaml:131-151 -->

### 6.1 The readiness probe fails and traffic stops arriving

**Signal** — the pod leaves the Service's endpoints; `kubectl get pods` shows `READY 0/1` while the container
stays up.
**Meaning** — the container answers, but its readiness group reports down. The group is the framework's own:
a database that cannot be reached and a `health` indicator that has failed both take it down.
**What to do** — check the logs for the datasource, check the Secret's three values and the database's
reachability from the pod. A restart does not fix a wrong URL and does fix a broken connection pool.

<!-- evidence: services/shopping/k8s/base/deployment.yaml:138-144, services/shopping/src/main/resources/application.yml:10-13 -->

### 6.2 The liveness probe fails and the container restarts

**Signal** — restarts with no readiness flap first; `kubectl describe` shows the container killed by the
liveness probe.
**Meaning** — six consecutive failures at a ten-second period on `/actuator/health/liveness`. The startup
probe exists so that a cold start is not one of those failures: it allows sixty attempts before the liveness
probe takes over.
**What to do** — read the log of the previous container. A memory limit is a suspect: the container asks for
768Mi, caps at 1.5Gi, and the JVM is told to use 75 % of the limit.

<!-- evidence: services/shopping/k8s/base/deployment.yaml:145-151, services/shopping/k8s/base/deployment.yaml:131-137 -->

### 6.3 Requests answer `409`

**Signal** — a client reports `409` with `{"error":"CONCURRENT_MODIFICATION"}`, or `{"error":"HANDOVER_STALE"}`
on a confirmation.
**Meaning** — two writes raced on one row document and one lost the optimistic lock; on a basket this can
happen on a read as well as on a command, because every answering route writes when a read moved anything.
A `HANDOVER_STALE` is the other shape: the page the customer confirmed from is older than the checkout's
handover, so nothing is ordered and nothing is lost.
**What to do** — tell the client to retry after re-reading; that is the contract. If `409` is frequent for one
customer, look for a client retry loop with two tabs open.

<!-- evidence: services/shopping/src/main/java/shop/shopping/BasketErrorAdvice.java:270-272, services/shopping/src/main/java/shop/shopping/basket/BasketService.java:272-308, docs/specs/basket/log.md:132 -->

### 6.4 Requests answer `503 OFFER_READ_UNAVAILABLE`

**Signal** — an add or a quantity command answers `503`.
**Meaning** — the offer read failed and there is no snapshot to describe the row with: the command that would
have stored it is refused. A render of a basket that already holds the row does not answer `503`; it greys the
row and reports `unavailable` with `stale: true`.
**What to do** — nothing in this service. The provider (today: the fixture) is the failing dependency; the
row is blocked from handover until a read succeeds, which is the recorded decision.

<!-- evidence: services/shopping/src/main/java/shop/shopping/basket/BasketService.java:320-335, docs/specs/basket/log.md:113 -->

### 6.5 Every request answers `401`

**Signal** — all routes, including the basket and checkout ones, answer `401` with an empty body.
**Meaning** — no token validated. Either the issuer address is wrong for this environment, or the identity
provider is down and the issuer's keys cannot be fetched.
**What to do** — check `JWT_ISSUER_URI` in the pod's ConfigMap and the realm's reachability. The packaged
default names `keycloak.invalid`, a domain reserved by RFC 2606, precisely so this failure is a start-up
failure in a deployment that states nothing rather than a silent trust in a stranger.

<!-- evidence: services/shopping/src/main/resources/application.yml:25-26, services/shopping/src/main/java/shop/shopping/AppConfiguration.java:93-104 -->

### 6.6 Every basket and checkout request answers `403`, but `/actuator/env` works

**Signal** — `403` on every `/baskets` and `/checkouts` route, with an empty body, from a client whose token
works elsewhere.
**Meaning** — the token is valid but carries no `customer` scope. A realm-`shopping` service token is exactly
that shape, and so is a customer token minted with the wrong client scope.
**What to do** — read the token's `scope` claim. The service demands `SCOPE_customer` and has no second
authority; there is no role to grant.

<!-- evidence: services/shopping/src/main/java/shop/shopping/Scopes.java:10, services/shopping/src/main/java/shop/shopping/AppConfiguration.java:73-90 -->

### 6.7 An add answers `404 OFFER_NOT_FOUND` for an offer that exists

**Signal** — the catalogue lists the offer; the basket says it does not exist.
**Meaning** — the deployed catalogue is the fixture, and the fixture knows only the offers its seed names. An
offer nobody seeded is answered as removed without a description, which is the `404` the contract expects for
an unknown id.
**What to do** — add the offer to the seed and redeploy; do not read the `404` as a code defect.

<!-- evidence: services/shopping/docs/offer-fixture.md:44-60, services/shopping/k8s/base/configmap.yaml:53-67 -->

### 6.8 Every confirmation answers `503 FULFILMENT_UNAVAILABLE`

**Signal** — `POST …/confirmation` answers `503` with the code alone, the checkout stays `confirmed`, and the
line `FULFILMENT_UNAVAILABLE answers 503` is in the log.
**Meaning** — one of four things, and the log's message distinguishes two of them: fulfilment did not answer
(timeout, connection refused, `5xx`), the token endpoint issued no token, or fulfilment rejected our
credential with `401`/`403`. The customer's data is not the problem, which is why the checkout stays frozen
and only an identical retry is allowed.
**What to do** — check fulfilment's reachability at `checkout.fulfilment.base-url`, then the realm and the
`shopping-fulfilment` Secret's `client-secret`. When the dependency is back, the customer's retry re-sends the
byte-identical order and fulfilment answers `200 duplicate` if the first call had landed. Do **not** delete the
checkout's row to "unstick" it: that row is the only copy of an order that may already exist.

<!-- evidence: services/shopping/src/main/java/shop/shopping/checkout/FulfilmentOrderIntakeClient.java:36-57, services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:200-229, services/shopping/src/main/java/shop/shopping/BasketErrorAdvice.java:299-300 -->

### 6.9 A confirmation answers `502 FULFILMENT_REFUSED`

**Signal** — `502` with fulfilment's own `code` (`ORDER_INCOMPLETE`, `ORDER_HASH_CONFLICT`,
`REQUEST_REJECTED`) and, for the first, a `missing[]` naming the order parts it refused; the checkout is back
to `open` afterwards.
**Meaning** — fulfilment looked at the order and accepted nothing. The checkout released the frozen order, kept
the recipient and the delivery, and the customer can repair and confirm again.
**What to do** — read `missing[]` and compare it with what the order carried. `ORDER_INCOMPLETE` on `lines.name`
is what a failed offer read produces; `ORDER_HASH_CONFLICT` means a different order arrived under a hash
fulfilment already holds, which needs both sides' records rather than a retry. Nothing here is retryable
unchanged.

<!-- evidence: services/shopping/src/main/java/shop/shopping/checkout/FulfilmentOrderIntakeClient.java:210-227, services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:221-229, docs/specs/checkout/prove-of-done.md:74 -->

### 6.10 Every confirmation answers `422 CHECKOUT_NOT_READY`

**Signal** — the refusal names reasons in the same order every time, and the same checkout refused once keeps
refusing.
**Meaning** — the guard refused: a delivery that is not chosen, a method that cannot carry the content, a
recipient with a blank component, an invoice without a name or tax id, or a line the offer read left without
its identifiers. `missing[]` names the blank components as payload paths; the reasons name the conditions.
**What to do** — read the pair together. `RECIPIENT_MISSING` with `missing: ["recipient"]` on a page that shows
a recipient is not a contradiction: the form shows the last used recipient, and the guard judges what the
checkout **holds** — the customer has to save it. If the reason is `OFFER_DETAILS_MISSING` for every checkout,
the catalogue fixture or the offer read is the failing dependency, not the customer.

<!-- evidence: services/shopping/src/main/java/shop/shopping/checkout/CheckoutGuard.java:14-24, services/shopping/src/main/java/shop/shopping/checkout/GuardReason.java:19-40, services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:325-345 -->

### 6.11 A `PATCH` answers `422 CHECKOUT_NOT_OPEN`

**Signal** — `{"error":"CHECKOUT_NOT_OPEN"}` on the delivery or the recipient route.
**Meaning** — the checkout is `confirmed` or `ordered`, so its content is frozen: the order exists or is being
handed over and nothing about it may move under fulfilment. The read still answers, with the delivery options
rendered read-only.
**What to do** — nothing. If the customer wants to change something after a `502`, the checkout is already back
to `open` and the edit will succeed.

<!-- evidence: services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:513-524, docs/specs/checkout/11-checkout-http-api.md:106-109 -->

### 6.12 A failed provider read answers `503` on the offer page and an uncoded `500` everywhere else

**Signal** — `GET /offers/…` answers `503 OFFER_READ_UNAVAILABLE`, while `GET /catalog/…`, `GET /search` and every
basket route answer an uncoded `500`; clients report "nothing loads" and, for the two list routes, no code they
can branch on.
**Meaning** — the provider did not answer, and only one of the four reads translates that. The offer read goes
through the shared `offer.OfferContentRead` port, whose adapter turns the provider's failure into
`OfferUnreadable`, and the one advice maps it to `503`. The two result-set reads and the delivery-time
configuration read keep the browsing slice's own unchecked type, which no advice maps, so they leave as the
framework's `500` — and because every basket route needs a readable configuration, a dead provider is a `500`
there too. The page is not uniform either: its offer read is translated, its configuration read is not, so one
page can answer `503` and `500` for two halves of the same outage.
**What to do** — check the provider first, and check the address the pod actually holds: a pod that lost
`browsing.provider.base-url` answers the packaged default `127.0.0.1:8090`, which in a cluster is nothing.

<!-- evidence: services/shopping/src/main/java/shop/shopping/browsing/ProviderOfferClient.java:88-98, services/shopping/src/main/java/shop/shopping/BasketErrorAdvice.java:105-124, services/shopping/src/main/java/shop/shopping/browsing/BrowsingService.java:20-28, services/shopping/src/main/java/shop/shopping/basket/ShipmentEstimates.java:45-51 -->

### 6.13 Offers read at the wrong price on one page and not another

**Signal** — the offer page shows one amount and the basket's row for the same offer shows another; or the
checkout's `422 PRICE_CHANGED` fires while the basket's numbers never moved.
**Meaning** — the two slices read different sources. The three read routes and the checkout's re-pricing read
the provider at `browsing.provider.base-url`; the basket's price and availability come from the seeded fixture
in `basket.offer-fixture`. A deployment that seeds one amount and serves another is reading two catalogues,
and both are behaving as built.
**What to do** — decide which one is authoritative for the run, and align the seed with the provider's
documents. A fault profile still left on the Deployment (`browsing.provider.fault`) is the other cause of the
same symptom and is the one to rule out first.

<!-- evidence: services/shopping/src/main/java/shop/shopping/basket/BasketConfiguration.java:74-91, services/shopping/src/main/java/shop/shopping/browsing/ProviderOfferClient.java:44-50, services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:455-461 -->

### 6.14 What has no signal at all

The repository declares no alert, no dashboard and no threshold, so the eleven situations above are found by a
client's report, a probe's state or a human reading a log. Chapter 12 records that as the manual's biggest
gap rather than as a procedure.

<!-- evidence: services/shopping/src/main/resources/application.yml:116-119, services/shopping/k8s/base/deployment.yaml:131-151 -->
