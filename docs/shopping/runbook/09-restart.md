## 9 Restart and recovery

What survives, what is re-derived, and what nobody has written down.

### 9.1 What survives, and it is the important half

Both aggregates are stored as one JSONB document per row, and the basket's write happens before its events
are published. A restarted process therefore reads exactly what the customer last saw: the basket's rows,
quantities, selection flags, prices and four totals; the checkout's handover, delivery choice, recipient, the
frozen order's `orderHash` and `placedAt`, the amount the payment confirmed, and fulfilment's own reference.
Each specification's acceptance run restarted the pod mid-scenario and compared both sides — the basket's
content and the checkout's whole view.

<!-- evidence: services/shopping/src/main/resources/db/changelog/0001-basket.yaml:3-39, services/shopping/src/main/resources/db/changelog/0003-checkout-process.yaml:3-6, docs/specs/checkout/prove-of-done.md:70 -->

### 9.2 What is re-derived, and why that is visible to a customer

Three things do not survive, and all three are the price of the stand-ins rather than of the design:

- the basket fixture's per-offer read counters, so after a restart a row that had gone out of stock can be
  answered as available again until the catalogue is asked enough times;
- the fulfilment token cache, so the first confirm after a restart mints a token — a token endpoint that is
  down at that moment looks like a fulfilment outage;
- the checkout guard's verdict, which is never stored: it is recomputed on the next read, from the row.

The specification records the first as the demonstrated limit of the restart row rather than as a defect:
content is durable, a *derived* availability and a *cached* credential are not.

<!-- evidence: services/shopping/docs/offer-fixture.md:100-110, services/shopping/src/main/java/shop/shopping/checkout/ServiceTokenClient.java:31-43, services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcess.java:11-23 -->

### 9.3 Recovery order

The service has three hard dependencies at start and one soft one. Start them in this order:

1. **The database.** Liquibase runs at start and creates or migrates four domain tables, and a pod that
   cannot reach it does not become ready.
2. **The identity provider.** The issuer's keys are fetched lazily, on the first token; a pod starts without
   it and answers `401` until it is reachable. The same realm issues the token the order hop presents, so a
   realm outage is also a `503` on every confirm.
3. **Fulfilment.** Not needed to serve, needed to finish a checkout — and a fulfilment that is down leaves
   checkouts `confirmed` with their orders frozen, which is recoverable by a retry rather than lost.
4. **The collector**, if it is deployed at all — the application exports to it and does not need it to serve
   traffic. A missing collector loses telemetry, not requests.

There is nothing to replay and nothing to rebuild: the events the basket publishes are in-process and have
no consumer in this increment, and the checkout publishes none at all, so a restart neither loses a queued
message nor needs one re-delivered.

<!-- evidence: services/shopping/src/main/resources/application.yml:14-26, services/shopping/k8s/overlays/k3d/deployment-patch.yaml:31-53, services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessEditor.java:71-84 -->

### 9.4 What is not written down

**GAP-3 — No backup, restore or disaster-recovery procedure.** No backup manifest, job, retention policy or
restore runbook exists in this repository. The four tables' recoverability is the database's, and this
repository does not say what that is. It matters more than it did before the checkout: a `confirmed` checkout
whose row is lost is an order that may exist in fulfilment with nothing on this side that names it. Closing
it needs the database's own backup policy stated, and a restore that was actually run once.

<!-- evidence: services/shopping/src/main/resources/db/db.changelog.yaml:29-44, services/shopping/k8s/base/configmap.yaml:1-28 -->
