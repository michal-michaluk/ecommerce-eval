## 3 Errors, idempotency and retries

One code per refusal, one body shape per family, and two refusals a client must retry or repair. The rules
below hold for every route — the three catalogue reads, the six basket routes and the four checkout routes — so
they are stated once instead of per operation.

<!-- evidence: services/shopping/src/main/java/shop/shopping/BasketErrorAdvice.java:28-50 -->

### 3.1 The refusal bodies

A refused command, in its plainest shape:

```json
{"error": "OFFER_NOT_FOUND", "offerId": "OF-0000"}
```

A body the command could not take:

```json
{"errors": [{"field": "quantity", "message": "quantity must be at least 1"}]}
```

Fields that do not apply are omitted, not sent as `null`: the advice serialises with `NON_NULL`, so
`basketId` and `reasons` are absent when the code does not name them. A client branches on `error` and reads
the field that code names. No message, no stack trace and no human text about the refusal reaches a client —
the `message` in the second body is the rule a component states, which is the client's own fault to fix.

<!-- evidence: services/shopping/src/main/java/shop/shopping/BasketErrorAdvice.java:289-304, services/shopping/src/main/java/shop/shopping/BasketErrorAdvice.java:511-523 -->

The checkout widens that plain shape, one record per fact a client has to act on, and every one of them
keeps `error` first:

| Code | Body beside `error` |
|---|---|
| `HANDOVER_STALE` | `revision`, `heldRevision` |
| `INVOICING_DATA_INCOMPLETE`, `CHECKOUT_NOT_READY` | `reasons[]`, `missing[]` |
| `DELIVERY_METHOD_UNKNOWN`, `DELIVERY_LOCATION_MISSING`, `DELIVERY_METHOD_NOT_FEASIBLE` | `methodCode`, and `reason` where the policy stated one |
| `PRICE_CHANGED` | `difference` with its three movements |
| `PAYMENT_AMOUNT_MISMATCH` | `confirmed`, `total` |
| `FULFILMENT_REFUSED` | `code` (fulfilment's), `missing[]` |

<!-- evidence: services/shopping/src/main/java/shop/shopping/BasketErrorAdvice.java:440-477, services/shopping/src/main/java/shop/shopping/BasketErrorAdvice.java:480-509 -->

`OF-0000` in the example above is the identity the contract of record uses for "an offer nobody sells": the
fixture does not know it, and that is what makes it a `404`. Any unseeded identity answers the same way.

<!-- evidence: services/shopping/docs/offer-fixture.md:58-58 -->

### 3.2 The statuses and the codes

| Status | Code | When | Fields |
|---|---|---|---|
| `400` | — | a component the command does not declare, a value that does not read as its type, or a violated constraint | `errors[]` with `field` and `message` |
| `401` | — | no token, or a token the issuer did not sign | empty body |
| `403` | — | a valid token without the customer scope | empty body |
| `404` | `BASKET_NOT_FOUND` | the basket does not exist — or belongs to another customer | `basketId` |
| `404` | `OFFER_NOT_FOUND` | the offer is not in the basket, or the provider does not sell it — one code for both slices, because the fact is the same | `offerId` |
| `404` | `PAGE_OUT_OF_RANGE` | the page a listing was asked for is past the last one the set holds | `page`, `pages` |
| `404` | `NO_RESULTS` | a facet combination the provider answered with nothing | `applied[]` |
| `404` | `CHECKOUT_NOT_FOUND` | no handover was ever accepted for that basket — or it belongs to another customer | `basketId` |
| `409` | `CONCURRENT_MODIFICATION` | the write lost the optimistic lock | none |
| `409` | `HANDOVER_STALE` | the confirmation states a revision older than the one the checkout holds | `revision`, `heldRevision` |
| `422` | `QUANTITY_NOT_POSITIVE` | a quantity below one | none |
| `422` | `CURRENCY_MISMATCH` | the offer is priced in another currency | none |
| `422` | `NOTHING_SELECTED` | a handover with nothing selected | none |
| `422` | `BLOCKED_BY_ITEMS` | a selected row is out of stock or unavailable | `reasons[]` |
| `422` | `BASKET_INACTIVE` | the basket is archived | none |
| `422` | `OFFER_UNAVAILABLE` | a quantity change on a row that is unavailable | none |
| `422` | `CHECKOUT_FROZEN` | a handover arrives on a checkout whose order is frozen | none |
| `422` | `CHECKOUT_NOT_OPEN` | a `PATCH` on a checkout that is `confirmed` or `ordered` | none |
| `422` | `CHECKOUT_NOT_READY` | the guard refused the confirmation | `reasons[]`, `missing[]` |
| `422` | `DELIVERY_METHOD_UNKNOWN` | the method is not a configured, enabled entry | `methodCode` |
| `422` | `DELIVERY_LOCATION_MISSING` | the destination is absent or of the other kind | `methodCode` |
| `422` | `DELIVERY_METHOD_NOT_FEASIBLE` | the policy excludes the method for this content | `methodCode`, `reason` |
| `422` | `INVOICING_DATA_INCOMPLETE` | an invoice is wanted and its name or tax id is blank | `reasons[]`, `missing[]` |
| `422` | `QUERY_REQUIRED` | a search with no query text at all — refused, never widened to everything | none |
| `422` | `PRICE_CHANGED` | the re-priced total is not the one the page showed | `difference` |
| `422` | `PAYMENT_DECLINED` | the payment service answered that the payment did not happen | none |
| `422` | `PAYMENT_AMOUNT_MISMATCH` | the confirmation states another amount than the total | `confirmed`, `total` |
| `502` | `FULFILMENT_REFUSED` | fulfilment looked at the order and accepted nothing | `code`, `missing[]` |
| `503` | `OFFER_READ_UNAVAILABLE` | the offer could not be read and has no snapshot to grey the row with | none |
| `503` | `PAYMENT_UNAVAILABLE` | the payment confirmation could not be obtained | none |
| `503` | `FULFILMENT_UNAVAILABLE` | fulfilment did not answer, or rejected our credential | none |

: Every refusal this service raises or answers, with the status the contract gives it.

<!-- evidence: services/shopping/src/main/java/shop/shopping/BasketErrorAdvice.java:105-124, services/shopping/src/main/java/shop/shopping/checkout/CheckoutController.java:85-105, docs/specs/checkout/11-checkout-http-api.md:301-320 -->

Three consequences of the `400` row are worth stating because they are easy to get wrong. A **probe that is no
calendar time is a `400` too** — `confirm_at` is the one request value this service parses rather than binds, so
`confirm_at=yesterday` reaches no converter and is answered with `{"errors": [{"field": "confirm_at", …}]}`
rather than the uncoded `500` a parser's own exception would leave. An **unknown component is refused**, not
ignored: a typo in a field name would otherwise drop the value the client meant
to send and the service would answer `200` to a command it never received. A **missing component of a
checkout body is also a `400`** — a recipient without a phone is refused as a component, not as a guard
verdict — because the command genuinely does not read as itself. And a `400` names the components, never the
servlet path — the framework's own error page reports where the request was routed, which is not what a
client has to fix.

<!-- evidence: services/shopping/src/main/java/shop/shopping/BasketErrorAdvice.java:133-169, services/shopping/src/main/resources/application.yml:3-9, docs/specs/checkout/prove-of-done.md:36 -->

`422` rather than `409` for a refused command is a recorded deviation from the service's own HTTP doctrine:
the executable scenario of record writes it that way, and the scenario is the contract. `409` is reserved
for a lost optimistic lock and for a stale revision.

<!-- evidence: services/shopping/src/main/java/shop/shopping/error/ShoppingException.java:22-61, docs/specs/basket/log.md:114 -->

Four of those codes belong to the catalogue reads, and their bodies are the smallest in the vocabulary. A page
past the end carries the page asked for and the count the set holds, because a code alone does not say how far
past the end the client went. A combination that matched nothing carries the facets the query applied, so the
page can offer the way back instead of an empty list. A search with no text carries nothing but its code. And
`OFFER_NOT_FOUND` is shared with the basket: the basket refuses an add for an offer the provider no longer
sells, the offer page refuses a read of an offer nobody sells, and both answer the same code because both answer
the same fact. `QUERY_REQUIRED` is refused before the provider is called at all.

<!-- evidence: services/shopping/src/main/java/shop/shopping/BasketErrorAdvice.java:166-185, services/shopping/src/main/java/shop/shopping/error/ShoppingException.java:188-203, services/shopping/src/main/java/shop/shopping/browsing/BrowsingService.java:115-122 -->

`CHECKOUT_NOT_READY` is the one refusal no exception carries: the guard raises nothing, and the confirm
handler renders the verdict it already holds. It is delivered in the same envelope, with `reasons[]` in the
guard's own order and `missing[]` naming the blank components as payload paths. C1, C2 and C5 name no
component, so a refusal on those alone carries `missing: []`.

<!-- evidence: services/shopping/src/main/java/shop/shopping/checkout/CheckoutController.java:30-34, services/shopping/src/main/java/shop/shopping/checkout/GuardReason.java:20-32 -->

For the basket, `reasons[]` is an array of objects: `{"offerId", "status", "stale"}` per blocking row, so a
client greys exactly the rows the service names instead of parsing a message. `stale` on a blocking reason is
the difference between "the offer is gone" and "we could not read it". The checkout's `reasons[]` is an array
of strings, and the two shapes never appear in one answer.

<!-- evidence: services/shopping/src/main/java/shop/shopping/handover/HandoverRefusal.java:10-20, services/shopping/src/main/java/shop/shopping/checkout/GuardReason.java:19-40 -->

An error the contract gives no status — the amount and currency refusals of the value types, and the CRM's
one code, which never reaches the wire — is rethrown and the framework answers `500` without a message:
those are not a client's refusal, and pretending otherwise would invite a client to branch on a programming
error.

<!-- evidence: services/shopping/src/main/java/shop/shopping/BasketErrorAdvice.java:289-304 -->

### 3.3 Four refusals are also an incident

The four refusals an operator has to find afterwards are logged, once each, where every answer passes: a
write that lost the race logs the aggregate and the route it lost on, a handover the customer could not
complete logs the basket and the offers that blocked it, a handover checkout turned away as stale logs both
revisions, and the three `503`s log the code and the status — which is why an outage is the one fault an
operator can read without a reproduction. None of the lines carries a token or a body.

<!-- evidence: services/shopping/src/main/java/shop/shopping/BasketErrorAdvice.java:192-196, services/shopping/src/main/java/shop/shopping/BasketErrorAdvice.java:258-270 -->

### 3.4 Idempotency, without an idempotency header

The service has no `Idempotency-Key` header and no dedupe table. It does not need one for the commands it
offers, and the reasons are worth knowing before you retry:

| Command | Repeat behaviour |
|---|---|
| set a row's quantity | absolute, so the second call writes the same number — and the answer reports the same totals |
| remove | a row that is not there is refused with `OFFER_NOT_FOUND`, and a bulk removal of nothing is a no-op |
| select | the same selection applied twice changes nothing after the first |
| hand over | the same content re-composes the same handover: same identity, same revision, same totals, and nothing crosses a second time |
| choose a delivery, save a recipient | absolute replacement of one block, so the same body twice leaves the same state |
| confirm | `201` the first time and `200` with `duplicate: true` on a repeat — the same `orderHash` and the same `processingId`, **never a second order** |

<!-- evidence: services/shopping/src/main/java/shop/shopping/basket/BasketEditor.java:212-218, services/shopping/src/main/java/shop/shopping/basket/BasketService.java:258-263, services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:171-178, docs/specs/checkout/11-checkout-http-api.md:236-240 -->

The handover's identity is a digest of the rows and the totals, so a repeat of unchanged content is
recognised without a header. The estimate is deliberately not part of it: it is clock-derived, and an
identity that moved at midnight would make every handover of an untouched basket a new one.

<!-- evidence: services/shopping/src/main/java/shop/shopping/handover/Handover.java:124-155, docs/specs/basket/log.md:134 -->

The confirmation's identity is the order's: `orderHash` and `placedAt` are minted once, at the freeze, and
stored, so a retry re-sends the byte-identical body and fulfilment answers `200 duplicate` when the first
call landed. A checkout already `ordered` answers from its own row and calls fulfilment never.

<!-- evidence: services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessEditor.java:130-155, services/shopping/src/main/java/shop/shopping/checkout/OrderIntake.java:15-22 -->

### 3.5 What to do with each retryable answer

`409` means the aggregate changed between the read your write was composed from and the write itself. Retry
the call — after re-reading, if your client composes the body from state. It is the only refusal in this
vocabulary that a retry fixes by itself.

Nothing else is retryable unchanged. `503` means a dependency could not be read or reached: for the basket
the row you asked to add has no snapshot, for the checkout the payment or the order hop did not answer. A
`503 FULFILMENT_UNAVAILABLE` is the one case where the retry is **the same body**: the order is frozen, so
retrying the confirm is safe and is the documented recovery. A `502 FULFILMENT_REFUSED` is not: nothing was
accepted, the checkout returned to `open`, and the data has to be repaired before confirming again. A `422`
is a statement about the basket or the checkout, and retrying it unchanged produces the same answer.

<!-- evidence: services/shopping/src/main/java/shop/shopping/checkout/OrderIntake.java:24-30, services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:221-229, services/shopping/src/main/java/shop/shopping/basket/BasketService.java:320-335 -->

Because every basket answering route pulls, a `409` can also reach a `GET` on a basket. That is the price of
availability that moves without an event transport, it is recorded as a deviation, and a client that treats
a `409` on a basket read as retryable is correct. The checkout's read stores nothing, so it cannot answer
`409`.

<!-- evidence: docs/specs/basket/log.md:132, docs/specs/basket/log.md:135, services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:116-119 -->
