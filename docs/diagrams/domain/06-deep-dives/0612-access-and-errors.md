# 0612 — Every route declares its scope, and an undeclared route answers 403

**Zoom L4 — access and errors.** Both services are stateless JWT resource servers whose whole authorisation model is one
explicit matcher list terminated by `anyRequest().denyAll()`. A missing token answers `401`; a token without the route's
scope answers `403`, and neither body is written (`services/shopping/src/main/java/shop/shopping/AppConfiguration.java:72-81`,
`services/fulfillment/src/main/java/shop/fulfillment/AppConfiguration.java:104-113`). A path no matcher declares answers
`403` because `denyAll()` caught it, whether a controller exists or not. Refusals leave as **one** exception type per
context, rendered once, and a failure the advice does not route answers `500` with no message
(`services/fulfillment/src/main/resources/application.yml:25-26`).

```mermaid
flowchart TD
  R["request"] --> T{"signed by the configured issuer?"}
  T -->|"no: 401, empty body, Bearer challenge"| E1["refused"]
  T -->|"yes"| D{"does a route matcher declare this path?"}
  D -->|"no: 403 via denyAll"| E2["refused"]
  D -->|"yes"| S{"does the token carry that route's authority?"}
  S -->|"no"| E3["403, empty body"]
  S -->|"yes"| H["handler"] --> X["refusal: the context's one exception"] --> ADV["the single advice"]
  ADV -->|"routed constant"| OK["status and envelope, error first"]
  ADV -->|"unrouted constant"| R5["rethrow: 500, no message"]
```

## Shopping: one authority, thirteen customer routes

`SCOPE_customer` and nothing else — no route adds a role or a second matrix
(`services/shopping/src/main/java/shop/shopping/Scopes.java:5`).

| Method and path | Declared at |
|---|---|
| `GET /catalog/**` | `services/shopping/src/main/java/shop/shopping/AppConfiguration.java:57` |
| `GET /search` | `services/shopping/src/main/java/shop/shopping/AppConfiguration.java:58` |
| `GET /offers/**` | `services/shopping/src/main/java/shop/shopping/AppConfiguration.java:59` |
| `GET /baskets` | `services/shopping/src/main/java/shop/shopping/AppConfiguration.java:60` |
| `GET /baskets/{basketId}` | `services/shopping/src/main/java/shop/shopping/AppConfiguration.java:61` |
| `PATCH /baskets/{basketId}/items` | `services/shopping/src/main/java/shop/shopping/AppConfiguration.java:62` |
| `PATCH /baskets/{basketId}/items/{offerId}` | `services/shopping/src/main/java/shop/shopping/AppConfiguration.java:63` |
| `PATCH /baskets/{basketId}/selection` | `services/shopping/src/main/java/shop/shopping/AppConfiguration.java:64` |
| `PATCH /baskets/{basketId}/checkout` | `services/shopping/src/main/java/shop/shopping/AppConfiguration.java:65` |
| `GET /checkouts/{basketId}` | `services/shopping/src/main/java/shop/shopping/AppConfiguration.java:66` |
| `PATCH /checkouts/{basketId}/delivery` | `services/shopping/src/main/java/shop/shopping/AppConfiguration.java:67` |
| `PATCH /checkouts/{basketId}/recipient` | `services/shopping/src/main/java/shop/shopping/AppConfiguration.java:68` |
| `POST /checkouts/{basketId}/confirmation` | `services/shopping/src/main/java/shop/shopping/AppConfiguration.java:69` |

`/actuator/health/**`, `/actuator/info` and `/error` are `permitAll`; `/actuator/**` needs a token and no scope (`services/shopping/src/main/java/shop/shopping/AppConfiguration.java:53-56`).

## Fulfilment: four scopes over fourteen route matchers

| Method and path | Authority | Declared at |
|---|---|---|
| `POST /orders` | `SCOPE_shopping-service` — and **only** this route | `services/fulfillment/src/main/java/shop/fulfillment/AppConfiguration.java:66` |
| `/orders`, any other method | `SCOPE_fulfillment-employee` | `services/fulfillment/src/main/java/shop/fulfillment/AppConfiguration.java:67` |
| `POST /processing/{processingId}/assignment` | `SCOPE_fulfillment-employee` | `services/fulfillment/src/main/java/shop/fulfillment/AppConfiguration.java:73-74` |
| `POST /processing/{processingId}/positions/{productNumber}` | `SCOPE_fulfillment-employee` | `services/fulfillment/src/main/java/shop/fulfillment/AppConfiguration.java:75-76` |
| `POST /processing/{processingId}/packing` | `SCOPE_fulfillment-employee` | `services/fulfillment/src/main/java/shop/fulfillment/AppConfiguration.java:77-78` |
| `POST /processing/{processingId}/readiness` | `SCOPE_fulfillment-employee` | `services/fulfillment/src/main/java/shop/fulfillment/AppConfiguration.java:79-80` |
| `POST /processing/{processingId}/issues` | `SCOPE_fulfillment-employee` | `services/fulfillment/src/main/java/shop/fulfillment/AppConfiguration.java:81-82` |
| `POST /processing/{processingId}/hold/resume` | employee **or** `SCOPE_fulfillment-resolver` | `services/fulfillment/src/main/java/shop/fulfillment/AppConfiguration.java:83-84` |
| `GET /issues` | `SCOPE_fulfillment-resolver` | `services/fulfillment/src/main/java/shop/fulfillment/AppConfiguration.java:90-91` |
| `GET /processing/{processingId}/pick-list` | `SCOPE_fulfillment-employee` | `services/fulfillment/src/main/java/shop/fulfillment/AppConfiguration.java:92-93` |
| `GET /processing/{processingId}/pick-workstation` | `SCOPE_fulfillment-employee` | `services/fulfillment/src/main/java/shop/fulfillment/AppConfiguration.java:94-95` |
| `GET /processing/{processingId}/documents/label` | `SCOPE_fulfillment-employee` | `services/fulfillment/src/main/java/shop/fulfillment/AppConfiguration.java:96-97` |
| `GET /processing/{processingId}/state` | `SCOPE_fulfillment-customer` | `services/fulfillment/src/main/java/shop/fulfillment/AppConfiguration.java:98-99` |
| `GET /processing/{processingId}` | employee **or** resolver | `services/fulfillment/src/main/java/shop/fulfillment/AppConfiguration.java:100-101` |

## `denyAll()` — the route nobody declared

The contract names two document routes and only the label is implemented. The goods-issue note answers `401` without a
token and `403` with any token, because **no matcher and no controller exist for it** — the shape `denyAll()` gives an
undeclared path (`docs/system/01-purpose-and-scope.md:65-68`,
`services/fulfillment/src/main/java/shop/fulfillment/AppConfiguration.java:46`). The design goal: a route added later
cannot become "any authenticated caller" by omission.

## One envelope, two taxonomies

| | shopping | fulfilment |
|---|---|---|
| the only exception, and its nested `enum Error` | `ShoppingException`, **36** constants (`services/shopping/src/main/java/shop/shopping/error/ShoppingException.java:10-68`) | `FulfillmentException`, **37** constants (`services/fulfillment/src/main/java/shop/fulfillment/kernel/FulfillmentException.java:9-46`) |
| routed to a status by the advice | 27 (`services/shopping/src/main/java/shop/shopping/BasketErrorAdvice.java:41-60`) | 16 of 37 (`services/fulfillment/src/main/java/shop/fulfillment/FulfillmentErrorAdvice.java:30-44`) |
| rethrown, so the framework answers `500` | 9 of the 36: the amount and currency value-type refusals, `QUANTITY_OUT_OF_RANGE`, the composition pair and `CRM_UNAVAILABLE` (`services/shopping/src/main/java/shop/shopping/BasketErrorAdvice.java:155-157`) | 21 of the 37, i.e. every constant not in the switch above (`services/fulfillment/src/main/java/shop/fulfillment/FulfillmentErrorAdvice.java:42`, `docs/system/03-crosscutting.md:49-51`) |
| envelope | `error` plus only the fields that code names, serialised `NON_NULL` (`services/shopping/src/main/java/shop/shopping/BasketErrorAdvice.java:271-285`) | `{error}` alone, plus `missing[]` on a `422`, `reasons[]` on `409 NOT_READY`, `openIssues` on `409 ISSUES_REMAIN` (`docs/system/03-crosscutting.md:57-62`) |
| refusal rendered outside the advice | `422 CHECKOUT_NOT_READY` — the guard raises nothing, so the controller renders its verdict (`services/shopping/src/main/java/shop/shopping/checkout/CheckoutController.java:88-89`) | none |

Fulfilment also renames six domain constants on the wire, because the contract fixes the code a client branches on:
`READINESS_REFUSED` is `NOT_READY`, `WORK_IS_ON_HOLD` is `ON_HOLD` (`docs/system/03-crosscutting.md:71-78`).

## What the customer route cannot check, and why

`GET /processing/{processingId}/state` checks the scope and **nothing else**: any `SCOPE_fulfillment-customer` token
reads any processing. That is not an oversight — the order carries no customer identity to compare against:

- the `Order` record has six components — hash, instant, lines, delivery, payment, invoicing — and no owner (`services/fulfillment/src/main/java/shop/fulfillment/kernel/Order.java:19-25`); the handover carries the same six (`services/fulfillment/src/main/java/shop/fulfillment/processing/OrderHandover.java:12-18`);
- the only customer-ish value that ever arrives is `Invoicing.buyerName`, a free-text name for the invoice, not a token subject (`services/fulfillment/src/main/java/shop/fulfillment/kernel/Invoicing.java:5`).

Recorded as decision `D13`, accepted with the risk stated (`docs/specs/fulfillment/spec.md:87`, `docs/decisions/operator-input.md:12`).
The same actuator consequence — a customer-scoped caller can read `/actuator/env` and `/actuator/prometheus`, because
that prefix needs a token and no scope — is `GAP-1` (`services/fulfillment/src/main/java/shop/fulfillment/AppConfiguration.java:65`).
