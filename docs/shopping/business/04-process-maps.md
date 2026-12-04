## 4 Process maps

One process crosses this service: a customer reading the catalogue, assembling a basket, handing it over, and
confirming it into an order. The map below names real route ids, and the two figures show where the service sits and what the
process does.

These maps are diagrams, not BPMN. They carry no pools, no gateways and no message hops, and they are not
conformant to any modelling standard — the shapes are chosen for a reader, not for a tool.

<!-- evidence: docs/specs/basket/index.md:60-74, docs/specs/checkout/index.md:51-59 -->

### 4.1 Where the service sits

![The shopping service between the customer, the simulated catalogue provider, the payment port, the CRM and fulfilment.](generated/shopping/diagrams/context.svg){#fig-business-context}

### 4.2 The process, end to end

![The steps a customer goes through, with the route that carries each one, from opening the basket to an archived basket.](generated/shopping/diagrams/process-basket-to-checkout.svg){#fig-business-process}

### 4.3 The steps, with what each one is worth

| Step | Route | What the customer gets | What can refuse it |
|---|---|---|---|
| read a category | `GET /catalog/{categoryId}` | a page of offers, the total and the facet counts | `404` a page past the end, `401`/`403` without the customer scope |
| run a query | `GET /search?q=` | the same page, with the facets the query applied | `422` no query text, `404` a combination that matched nothing |
| open an offer | `GET /offers/{offerNumber}` | the offer and the day it would arrive, in one answer | `404` an offer nobody sells |
| open the basket | `GET /baskets`, `GET /baskets/{basketId}` | the basket, its totals and one estimate per shipment | `404` for an unknown or foreign basket |
| add an offer | `PATCH …/items/{offerId}` | the basket after the add, pulled | `404` unknown offer, `503` unreadable offer, `422` currency |
| change a quantity | `PATCH …/items/{offerId}` | the basket after the change | `422` quantity below one, `422` unavailable row |
| remove | `PATCH …/items` | the basket after the removal | `404` offer not in the basket |
| tick or untick | `PATCH …/selection` | the basket the new selection prices | `404` offer not in the basket |
| go to checkout | `PATCH …/checkout` | the handover's identity, revision and totals | `422` nothing selected, `422` blocked by items, `422` inactive basket, `422` frozen checkout |
| open the checkout | `GET /checkouts/{basketId}` | the whole page: re-priced lines, the difference, the delivery options, the recipient, the guard | `404` no handover for that basket |
| choose the delivery | `PATCH …/delivery` | the page again, priced with the chosen method | `422` unknown, missing destination or infeasible method, `422` checkout not open |
| give the recipient | `PATCH …/recipient` | the page again, with the recipient stored | `422` incomplete invoicing, `400` a blank component, `422` checkout not open |
| confirm | `POST …/confirmation` | the order: its identity, fulfilment's reference and the amount paid | `409` stale or concurrent, `422` not ready, price changed, payment, `502`/`503` fulfilment |
| read the page again | `GET /checkouts/{basketId}` | the same order, the same reference — never a second one | nothing: the read always answers |

<!-- evidence: services/shopping/src/main/java/shop/shopping/basket/BasketService.java:98-167, services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:117-177, docs/specs/checkout/11-checkout-http-api.md:12-16 -->

### 4.4 What leaves the service, and what does not

Three things cross the boundary of the slices. An **offer observation** comes in — today from a read, later
from an event — and changes what a row says about its offer without changing what the customer asked for. A
**handover** goes from the basket to the checkout in process. An **order** goes out to fulfilment, over HTTP,
blocking the customer's request, and the only thing that comes back is a reference and a state.

Neither in-process crossing is asynchronous, and the outbound one is not either: there is no broker, no topic
and no outbox, which is why the customer's own request is what refreshes availability and what carries the
order.

<!-- evidence: services/shopping/src/main/java/shop/shopping/handover/CheckoutHandovers.java:4-18, services/shopping/src/main/java/shop/shopping/basket/BasketService.java:272-281, services/shopping/src/main/java/shop/shopping/checkout/OrderIntake.java:15-22, services/shopping/k8s/base/configmap.yaml:9-10 -->
