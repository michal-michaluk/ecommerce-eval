## 11 Recorded decisions

This repository keeps no architecture decision records — the index in chapter 12 is empty, and it says so
rather than being filled. What it does keep is a decision register beside each specification: one row per
decision, each naming what was decided, why, and what it superseded. Those registers are the only place the
rationale of this build survives, so the rows that shaped the code are indexed here.

<!-- evidence: docs/specs/basket/log.md:1-4, docs/specs/checkout/log.md:1-3 -->

### 11.1 Basket scope decisions

| Id | Decision | Consequence in the code |
|---|---|---|
| D38 | the offer read is answered by a fixture adapter in this increment | one implementation of the port, seeded from a ConfigMap key |
| D39 | the transport of offer events is deferred; the application path is in scope | an ingestion command with no listener, exercised by tests |
| D42 | one active basket per customer, enforced by a unique index | a partial index in the schema, not a check in the service |
| D45 | no Pact contract and no simulator service; the executable scenarios are the contract | a `prove` scenario run by one shell entry point |

<!-- evidence: docs/specs/basket/log.md:108, docs/specs/basket/log.md:109, docs/specs/basket/log.md:112, docs/specs/basket/log.md:115, services/shopping/src/main/java/shop/shopping/basket/BasketConfiguration.java:65-83, services/shopping/src/main/resources/db/changelog/0001-basket.yaml:41-47 -->

### 11.2 Basket contract decisions

| Id | Decision | Consequence in the code |
|---|---|---|
| D44 | a refused command is `422`, and a read may create a basket | two recorded deviations, both in the error advice |
| D48 | one unchecked exception, in the `error` package, mapped once | every refusal is one type with an error constant |
| D50 | three removal scopes; the basket's currency is configuration | one removal route with a scope, a normalised currency value |
| D68 | a foreign basket answers `404`, never `403` | ownership is checked where a missing row is checked |
| D69 | `OFFER_UNAVAILABLE` names the one refusal element 07 left unnamed | the sixth `422` code |

<!-- evidence: docs/specs/basket/log.md:114, docs/specs/basket/log.md:118, docs/specs/basket/log.md:120, docs/specs/basket/log.md:137, docs/specs/basket/log.md:138, services/shopping/src/main/java/shop/shopping/BasketErrorAdvice.java:105-124 -->

### 11.3 Basket decisions about prices, availability and the handover

| Id | Decision | Consequence in the code |
|---|---|---|
| D40 | the ingestion path flattens the catalog's discount data | a row keeps a current price and a discount amount, never a percentage |
| D53 | the list price is never stored on a row and never prices a line | one type may carry it, and no row does |
| D55 | the availability decision takes the observation only | the previous outcome is not consultable, so a failed read cannot fail open |
| D51, D64 | the handover digest covers rows and totals, not the clock-derived estimate | a repeated handover of unchanged content keeps its identity across midnight |
| D72 | the deployed fixture's seed is configuration, and its counters are one process's | `replicas: 1` is load-bearing, not a default |

<!-- evidence: docs/specs/basket/log.md:110, docs/specs/basket/log.md:123, docs/specs/basket/log.md:125, docs/specs/basket/log.md:121, docs/specs/basket/log.md:134, docs/specs/basket/log.md:141, services/shopping/src/main/java/shop/shopping/basket/BasketItem.java:34-52, services/shopping/src/main/java/shop/shopping/handover/Handover.java:142-151 -->

### 11.4 Checkout decisions

| Id | Decision | Consequence in the code |
|---|---|---|
| D15 | payment is a confirmation behind a port, answered by a fake | one operation, a configured method code, three configured faults; no charge |
| D16 | the chosen method's price **replaces** the handover's delivery | `repricedTotals.delivery` is the choice's price and the delta is the reported difference |
| D23 | `ordered` archives the basket through a port | one interface in `order/`, implemented by the basket slice; the checkout never names a basket type |
| D25 | no `superseded` state: `open → confirmed → ordered` | three states in an enum, one editor method per transition |
| D27 | the guard's verdict is never stored | recomputed on every read while `open`; no column holds it |
| D29, D30 | a handover arriving on a frozen checkout is `CHECKOUT_FROZEN` | one error constant, refused before either key is read; the basket answers it on its own route |
| D37 | a guard refusal names the missing components in `missing[]` | payload paths beside the single code, on the read and on both write routes |
| D38 | a fulfilment refusal is split by kind | a definite `4xx` releases the row to `open`, an unknown outcome keeps it `confirmed` |
| D42, D55, D56 | `last_recipient` is written by `ordered`; the prefill is resolved on the read | one table keyed by customer, written in the transition's own transaction, never by a read |
| D45, D46 | the service scope comes from client credentials; faults are configuration | one token client with a cache, and one Spring property per fault instead of an endpoint |
| D47 | the running catalogue carries exactly two entries | `ALLEGRO_ONE_BOX` and `COURIER`; the two prototype rows never reach `deliveryOptions[]` |

<!-- evidence: docs/specs/checkout/log.md:26-28, docs/specs/checkout/log.md:41-43, docs/specs/checkout/log.md:47-50, docs/specs/checkout/log.md:57-58, docs/specs/checkout/log.md:70-74, docs/specs/checkout/log.md:75, docs/specs/checkout/log.md:91-92, services/shopping/src/main/resources/application.yml:49-99, services/shopping/src/main/java/shop/shopping/checkout/CheckoutConfiguration.java:14-23 -->

The checkout register is longer than the code it governs, and one row is worth naming because it is a
carve-out rather than a rule: D38's split has a fourth case in the code — a fulfilment `401`/`403` is our
credential, not the customer's data, so it keeps the checkout `confirmed` like a `5xx` and the retry is the
only repair.

<!-- evidence: docs/specs/checkout/log.md:58, services/shopping/src/main/java/shop/shopping/checkout/FulfilmentOrderIntakeClient.java:49-52 -->

### 11.5 Decisions taken while building, after the registers were written

Four facts in this document exist only because a tool or an implementation behaved differently from its
specification, and all four are recorded in the registers so a reader does not have to reconstruct them:

- The basket fixture's seed grew a `fault` and a `fault-after` key so that the failed-read path is
  observable over HTTP rather than only inside a test.
- The contract runner carries both tokens on its command line, because the runner in use offers no file or
  environment indirection for a variable.
- The checkout's fault switches are configuration properties of the fixture adapters, applied as one
  strategic-merge patch per profile, and re-applying the overlay is **not** a revert: an `env` entry added
  out of band stays until it is removed by name (D46).
- The checkout's prefill made the contract run stateful, so the runner deletes the ordering customer's
  `last_recipient` row before it starts; step 6's `"recipient": null` golden is untouched (D55).

<!-- evidence: docs/specs/basket/log.md:141, docs/specs/basket/prove-of-done.md:14-16, docs/specs/checkout/log.md:74, services/shopping/k8s/overlays/k3d/faults/README.md:25-30, docs/specs/checkout/log.md:91 -->

### 11.6 What the registers cannot answer

The registers record decisions, not measurements. No row states a latency, a volume or a conversion
figure, and all three specifications say so in their own words when they introduce their value hypotheses. A
reader looking for "how fast" or "how many" will not find it here, and chapter 13 records the absence as a
gap rather than estimating one.

<!-- evidence: docs/specs/basket/index.md:8, docs/specs/checkout/index.md:8, docs/specs/checkout/index.md:203, docs/specs/browsing-delivery/spec.md:321-324 -->
