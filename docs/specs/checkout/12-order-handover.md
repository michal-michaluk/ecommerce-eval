# 12 — Order handover to fulfilment

**Role:** the integration that makes the purchase a company obligation. This slice composes the `Order`, calls fulfilment's
`POST /orders` with `SCOPE_shopping-service` and maps every answer back onto the checkout's own state. The contract on the
other side is fulfilment's and is fixed there (`docs/specs/fulfillment/12-order-handover.md` §Contract, `11-fulfillment-http-api.md`
§Shape, fulfilment RULE-1…RULE-4); this element fixes only what **we** send, what we do with each answer, and how a failed call
leaves the customer.

**Transport:** synchronous HTTP, no broker — fulfilment D9 is the binding fact, and it is the only transport the architecture
docs currently allow (`docs/specs/fulfillment/12-order-handover.md` §Transport). The call blocks the customer's request
(index.md §Properties), so everything below is bounded by one request.

**Increment:** no `RestClient`/`WebClient` exists anywhere in `services/shopping/src/main` (index.md §Current code, row "Outbound
HTTP client to fulfilment"); the only one in the service is the test fixture's `WebClient` for Keycloak
(`services/shopping/src/test/java/shop/shopping/auth/AuthFixture.java:59`). This increment builds the port **and** the HTTP
adapter, because the far side is real and deployed
(`services/fulfillment/src/main/java/shop/fulfillment/processing/OrderIntakeController.java`), unlike the catalogue read of
element 14.

**Spec artifact:** the request body is fixed field by field below, and step 16 of
[`prototypes/checkout-api.prove.md`](prototypes/checkout-api.prove.md) is the step that reaches this adapter. A dedicated
`prototypes/fulfilment-intake.prove.md` is not part of this increment: the shape is fulfilment's contract of record, already
asserted by that element's own scenario, and duplicating it here would give one wire format two authorities.

## Port

Declared in the checkout slice and implemented by the adapter beside it — a secondary port, so both are package-private in
`shop.shopping.checkout` (`docs/arch/microservice-java-spring/code-structure.md:77-98`, `structure.slice-package-private`). The
basket slice's `OfferCatalog` is the pattern, package-private for the same reason (`basket/OfferCatalog.java:34`, D57).

```text
OrderIntake.accept(Order) → Intake

Intake = { processingId, state, duplicate }   # fulfilment's own `state` (pending), duplicate false on 201, true on 200

refusals (shopping's own exception type, `kernel/ShoppingException`, never an HTTP type):
  FULFILMENT_REFUSED      code: ORDER_INCOMPLETE | ORDER_HASH_CONFLICT | REQUEST_REJECTED, missing[]: [String]
                          # definite: fulfilment accepted nothing, so the checkout returns to open (D38)
  FULFILMENT_UNAVAILABLE  cause: timeout | 5xx | 401 | 403
                          # unknown: the checkout stays confirmed and only an identical retry is allowed (D38)
```

`Order` is the checkout slice's own immutable value and carries content only — no money, no seller, no order number, exactly the
four blocks fulfilment accepts (`services/fulfillment/src/main/java/shop/fulfillment/processing/OrderHandover.java:21-27`, fulfillment `spec.md` D5).

**`CHECKOUT_FROZEN` is not a refusal of this port.** `accept(Order)` only ever runs for a checkout whose order is already frozen
and stored, so it takes no state and answers nothing about one; a handover that arrives while the checkout is `confirmed` or
`ordered` is refused earlier, by the intake port, as `CHECKOUT_FROZEN` beside `HANDOVER_STALE` (D29, element 15) — which is why
the signature above gains no member and no third refusal for it.

## What we send — field by field

| Our field | Wire field | Fulfilment's rule it satisfies |
|---|---|---|
| `orderHash` | `orderHash` | the idempotency key; minted once per checkout and **stored**, never recomputed (see §Idempotency) |
| `placedAt` | `placedAt` | the instant the guarded action passed `[SRT 85-91]` — the moment the system has a "new order in the system" `[SRT 95]`; minted with the hash and stored, because it is part of our canonical form and of the body we re-send (`services/fulfillment/src/main/java/shop/fulfillment/kernel/Order.java:100-112`) |
| line `productNumber` | `lines[].productNumber` | required non-blank (`services/fulfillment/src/main/java/shop/fulfillment/kernel/OrderLine.java:14-19`); from element 14's offer read — the handover carries `offerId` and no product number (`services/shopping/src/main/java/shop/shopping/kernel/Handover.java:82-105`) |
| line `name` | `lines[].name` | required non-blank (`services/fulfillment/src/main/java/shop/fulfillment/kernel/OrderLine.java:19-21`); the catalogue title from element 14 |
| line `quantity` | `lines[].quantity` | `≥ 1` (`services/fulfillment/src/main/java/shop/fulfillment/kernel/OrderLine.java:22-24`); the handover's quantity verbatim |
| `delivery.methodCode` | `delivery.methodCode` | opaque, non-blank (`services/fulfillment/src/main/java/shop/fulfillment/kernel/Delivery.java:8-16`); the chosen method of element 04, never re-mapped |
| `delivery.location.kind` | `delivery.location.kind` | `PICKUP_POINT` \| `ADDRESS` (`services/fulfillment/src/main/java/shop/fulfillment/kernel/LocationKind.java:6-8`, used at `DeliveryLocation.java:16-17`) — our two names are these two names |
| `delivery.location.pointId` | `delivery.location.pointId` | required for `PICKUP_POINT`, `null` for `ADDRESS` (`services/fulfillment/src/main/java/shop/fulfillment/kernel/DeliveryLocation.java:24-28`) |
| recipient address | `delivery.location.address` | required for `ADDRESS` (`services/fulfillment/src/main/java/shop/fulfillment/kernel/Address.java:8-21`), filled from the recipient when the choice was `ADDRESS` — the customer gave one address (D14) |
| `payment.methodCode` | `payment.methodCode` | non-blank (`services/fulfillment/src/main/java/shop/fulfillment/kernel/Payment.java:10-17`); **the confirmation's `method` and nothing else** (D22) |
| invoicing `buyerName` | `invoicing.buyerName` | non-blank (`services/fulfillment/src/main/java/shop/fulfillment/kernel/Invoicing.java:14-16`): the invoice's `buyerName` when `invoice.needed`, else the recipient's `name` — fulfilment demands an invoicing block even for a consumer order, and `nip` is the one component it accepts absent (`services/fulfillment/src/main/java/shop/fulfillment/kernel/Invoicing.java:17-19`) |
| invoicing `nip` | `invoicing.nip` | `null` for a consumer order, the captured NIP otherwise (D12: carried, never validated) |
| recipient address | `invoicing.address` | required (`services/fulfillment/src/main/java/shop/fulfillment/kernel/Invoicing.java:20-22`) — the same address as the delivery's when the order is a consumer's |
| line set | `lines[]` | **one line per product number**, ascending, duplicates refused (`services/fulfillment/src/main/java/shop/fulfillment/kernel/Order.java:53-54,139-148` → `422 ORDER_INCOMPLETE` with `lines.productNumber`): the handover is keyed by `offerId` (`services/shopping/src/main/java/shop/shopping/kernel/Handover.java:82-89`), so two offers of one product would collide here — the composition refuses that before the call, and a `422` is the defect it would otherwise be |

**What never crosses:** prices, totals, currency, the seller party, the checkout id and the order number. Fulfilment carries no
money (fulfillment D5) and never edits the order `[SRT 98-108]`.

## `orderHash` — the checkout's own canonical form, versioned here

`orderHash` is the digest of the checkout's **own** versioned canonical form, `checkout-order/v1`
(`docs/specs/checkout/06-order.md` §Identity, RULE-1; the encoding follows fulfilment's own,
`services/fulfillment/src/main/java/shop/fulfillment/kernel/Order.java:100-112`): `sha256:` over the form's version, `placedAt`,
one record per line in ascending `productNumber` (`productNumber`, `name`, `quantity`), `delivery` (`methodCode`,
`location.kind`, `pointId`, the four address components), `payment` (`methodCode`) and `invoicing` (`buyerName`, `nip`, the four
address components), every component `<length>:<text>` or `-` when absent.

Fulfilment does not read that form. It **re-digests the request body into its own** `shop.fulfillment.order/v1` on arrival and
decides duplicates by comparing its own digest (`services/fulfillment/src/main/java/shop/fulfillment/processing/OrderIntakeService.java:45-52`,
fulfillment element 12 RULE-2); the submitted `orderHash` is the caller's claim and the key intake looks an order up by. The two
forms are therefore **independent by design** (element 06 §Identity) — ours only has to be stable, content-derived and unique, and
a change to it is `checkout-order/v2`, never a silent edit (the `basket-handover-v3` precedent, basket D51). A retry is safe
because the body is byte-identical, not because the two forms agree: same claim, same content, hence `200` with the same
`processingId`.

## Answers, and what each does to the checkout

| Fulfilment answers | Our state | The customer sees | Register |
|---|---|---|---|
| `201 {processingId, state: "pending"}` | checkout `order`, order reference stored (`orderHash`, `placedAt`, `fulfilment.processingId`, `fulfilment.state`) | `201` with the order reference (element 11 §4) | D13, fulfilment RULE-4 |
| `200 {duplicate: true, same processingId}` | checkout `order` — the order already existed | `200` + `duplicate: true`, the same reference | fulfilment RULE-2 |
| `422 {error: "ORDER_INCOMPLETE", missing: [...]}` | a **definite refusal**: nothing was accepted, so the checkout **returns to `open`**, the frozen order is discarded and the customer repairs the data the refusal names (element 03 RULE-13, D38) | `502 FULFILMENT_REFUSED` with `code` and `missing[]`, plus one non-technical message and the `checkoutId` as the support reference — never a confirmation screen (element 02 VIEW-25, D34) | fulfilment RULE-1 |
| `409 {error: "ORDER_HASH_CONFLICT"}` | the checkout **returns to `open`** and the frozen order is discarded (D38); the next confirm mints a new `placedAt` and therefore a new `orderHash`, so the conflict does not repeat | `502 FULFILMENT_REFUSED` with `code: "ORDER_HASH_CONFLICT"` — our stored hash named different content, which can only be a defect | `services/fulfillment/src/main/java/shop/fulfillment/kernel/FulfillmentException.java:17`, `services/fulfillment/src/main/java/shop/fulfillment/processing/OrderIntakeService.java:45-52` |
| `401`/`403` | checkout stays **`confirmed`** — a **deliberate carve-out from D38's test**: the rejection happens before intake, so nothing was accepted, but the repair is ours and not the data's, so the frozen order stands and the identical retry succeeds once the credential is restored (§Why a refusal is split in two) | `503 FULFILMENT_UNAVAILABLE`, one logged configuration fault: our credential is wrong, and the customer can do nothing about it | Q13 |
| any other `4xx` — a `400` from `@Valid`/Jackson on an unknown `location.kind`, a `404`, a `415` | a **definite refusal**: the checkout **returns to `open`** and the order is discarded (D38) | `502 FULFILMENT_REFUSED` with `code: "REQUEST_REJECTED"`: our body was refused before intake looked at it, which is a defect of ours, never the customer's | `OrderIntakeController.java:28-33` |
| timeout, `5xx` | checkout stays **`confirmed`** — the outcome is unknown, so only an identical retry is allowed (D38) | `503 FULFILMENT_UNAVAILABLE`; the retry is safe (see §Idempotency) | D9 |

**Why `502` and not `500`.** `422 ORDER_INCOMPLETE` is a valid answer from an upstream that refuses what we sent — a gateway
failure, not the customer's and not an unmapped code. `500` would say "the service broke in a way nobody named", and the client
could not tell it from a stack trace; `502` carries the upstream's own code, which is the only thing an operator needs to find
the defect. The basket's own `503 OFFER_READ_UNAVAILABLE` (`BasketErrorAdvice.java:79`) is the sibling of `503 FULFILMENT_UNAVAILABLE`,
which this element adds to the same switch (`BasketErrorAdvice.java:73-81`).

**Why a refusal is split in two.** The port has exactly two refusals, and **D38** makes each one a different checkout outcome, so
the discriminator is the port's own vocabulary and never a status-code guess here: **`FULFILMENT_REFUSED`** is a *definite* answer
— fulfilment looked at the order and accepted nothing — so the checkout **returns to `open`**, the frozen order is discarded and
the customer repairs the data; that is also the only path on which an `ORDER_HASH_CONFLICT` can clear itself, because the next
confirm mints a new `placedAt` and therefore a new hash. **`FULFILMENT_UNAVAILABLE`** keeps the checkout `confirmed` for **two
different reasons that agree on the outcome**: a timeout or a `5xx` is an *unknown* answer — the call may have landed — and a
**rejected credential** is not unknown at all, which is why it is written down as a carve-out rather than argued into D38. The
credential case is `confirmed` because the fault is ours and no data of the customer's can repair it: releasing would cost them the
frozen order, a re-price and a fresh payment request to fix nothing they did, while the identical retry succeeds as soon as the
credential is restored — and nothing in the meantime pretends an order exists, because the page shows the failure (element 02
VIEW-25). Either way only an identical retry is allowed — same `placedAt`, same `orderHash`, same body, answered `200 duplicate`
when the first call did land. Returning to `open` on an **unknown** outcome would re-price and re-compose content the customer
already agreed to and could admit a different order under the same checkout, and freezing after a **definite** refusal would leave
the customer holding an order fulfilment has already said it will not take. That is where D38's line is drawn, and the credential
carve-out is the one exception, stated here so nobody has to infer it. A **guard** refusal is the third case and the simplest:
nothing was frozen, the state stays `open` and the customer fixes what element 10 named.

**What a release keeps.** The recipient, the delivery choice and the payment confirmation stay stored (D14, D24) — a refusal never
costs the customer their form — and the next `Confirm` runs the whole sequence again, asking the payment port with the same
`checkoutId`, which is its provider-side idempotency reference (element 07 RULE-4, D36), so a released checkout is never a second
charge.

## Idempotency — the reason a retry is safe

`orderHash` **and** `placedAt` are minted once, when the confirm first passes the guard, and stored on the `CheckoutProcess` row
before the call: element 15 §Change list carries `orderHash`, `placedAt` and `processingId` as fields of that row, in the
changeset that creates the table, so a frozen order survives a restart and the retry reads it instead of minting a second one. A
retry therefore resends a byte-identical body: same hash, same content, same digest.

- Fulfilment keys intake by `orderHash` and compares its canonical digest: same hash + same content is `200` with the same
  `processingId`, same hash + different content is `409` (`services/fulfillment/src/main/java/shop/fulfillment/processing/OrderIntakeService.java:45-52`, fulfillment element 12 RULE-2).
- Recomputing `placedAt` on a retry would change the digest under the same hash and turn a safe retry into a `409` — that is why
  `placedAt` is stored, not read from the clock at call time.
- A retry of a call that **did** reach fulfilment but whose answer was lost is therefore answered `200 duplicate`: exactly one
  order exists, and the checkout records it.
- A **definite** refusal is the one path that discards the frozen order (D38): `orderHash`, `placedAt` and `fulfilment` are
  dropped with it — `order_body`, `order_hash` and `placed_at` cleared on the checkout row, `paid_total` back to `null` (element
  03 RULE-13) — so nothing is re-sent and the next confirm composes a new order under a new key. That is why the split matters
  here too — a byte-identical resend is only possible while the checkout stays `confirmed` (§Answers).

## Timeout, blocking and retries

| Concern | Decision |
|---|---|
| Blocking | the call is made inside the customer's request; there is no queue and no callback (fulfilment D9) |
| Connect timeout | `checkout.fulfilment.connect-timeout: 2s` — no material carries a measured latency, so this is a configuration default and not a claimed SLO (a timeout that fires is an outage, not a latency target) |
| Read timeout | `checkout.fulfilment.read-timeout: 10s` — long enough for intake's single load-and-save, short enough that the customer is not left on a spinner; the value is configuration, changed without a spec change |
| Retries inside the request | **none.** A blind retry hides an outage and multiplies the load that caused it; the request answers `503` and the retry is the customer's next confirm, which is safe by `orderHash` |
| Scheduled retry / outbox | **not in this increment.** It would need the pending order to be persisted and retried by a worker; that is a different transport decision, and fulfilment D9 fixes HTTP-nowhere-to-hide for this one |

The keys are `checkout.*`, this spec's own namespace, beside the sibling slice's `basket:` block (`application.yml:28`) and
element 09's `checkout.delivery.policy.fixture:` (`09-delivery-methods-policy.md:97-100`): a deployment overrides both values
without a spec change, and neither is a claimed SLO.

## Obtaining `SCOPE_shopping-service` — the one blocker (Q13)

The realm carries the scope and one client for it, and **every copy of that realm states both grants on the client** —
`directAccessGrantsEnabled: true` beside `serviceAccountsEnabled: true` (D45):

| Which copy | File | What reads it |
|---|---|---|
| the realm document this environment imports | `services/fulfillment/src/test/resources/iot-realm.json:287-299` | `run-apps` builds the shop-wide `catalog-keycloak`'s `keycloak-realm` ConfigMap from the services' own realm documents (`.agents/skills/run-apps/SKILL.md:126,166-176`), so realm `iot` answers the mint from this file |
| the stand-alone `iot` realm of a fulfilment-only deployment | `services/fulfillment/k8s/infra/keycloak.yaml:295-306` | that deployment's own Keycloak; parity with the document above is why the flag is set there too |
| the test double both services' tests mint against | `services/shopping/src/test/resources/shopping-realm.json:70-84` | `FulfilmentOrderIntakeTest`, `OrderIntakeTest` |

**Recommended, and what this spec assumes:** client-credentials against the existing `shopping-service-client`. The adapter mints
the token on the first call and caches it until shortly before expiry; the secret arrives from the deployment, never from the
repository. One flag on a client that already exists, one identity for both hops, no new client and no new user — no
production-code change at all (element 11 §Open questions Q13, `log.md` Q13).

**What proves it, and what it costs.** The mint is exercised live, not only against a mock: every `prove-local.sh` run confirms an
order (steps 16–17), and fulfilment answers only after `ServiceTokenClient` obtained a `SCOPE_shopping-service` token by
client-credentials from realm `iot` — the grant a realm refuses with `unauthorized_client` while
`serviceAccountsEnabled` is `false`. The password grant by the
`service` user that `run-apps` performs out of band (`.agents/skills/run-apps/SKILL.md:44`) keeps working, because the two grants
are independent flags. One caveat stays: Keycloak creates a client's service-account user **when it imports the realm**, so a flip
reaches a running Keycloak only through a re-import (a restart of the pod that mounts the realm directory) — a ConfigMap edit alone
changes nothing until then.

## Open questions

| ID | Question | Recommendation |
|---|---|---|
| Q13 (`log.md`, open) | how does shopping obtain `SCOPE_shopping-service`? | client-credentials on the existing `shopping-service-client` — §Obtaining the scope above |
| Q25 (new, **answered — D38**) | element 03 RULE-13 kept the checkout `confirmed` when fulfilment refused, while an operator reading of the brief expected `open` after any refusal. Which is the contract? | **Both, by kind — D38:** a **definite `4xx`** (`422 ORDER_INCOMPLETE`, `409 ORDER_HASH_CONFLICT`, any other `4xx`) means nothing was accepted, so the checkout **returns to `open`** and the customer repairs the data; a **`5xx` or timeout** means the outcome is unknown, so it **stays `confirmed`** and only an identical retry is allowed (§Answers, element 03 RULE-13). The split is the port's own two refusals, `FULFILMENT_REFUSED` and `FULFILMENT_UNAVAILABLE`, so no status code is interpreted twice |

## Recommendations

1. **Prove the replay across the refusal**, not just after a success: confirm, kill the answer (a `503` from a proxy), confirm
   again, and assert fulfilment holds one processing — that is the whole point of `orderHash` (element 11 step 17 proves the
   replay after success; the retry-from-`confirmed` path needs a fault-injecting proxy).
2. **Store `placedAt` with `orderHash`** — a recomputed clock is the single easiest way to turn a safe retry into a `409`.
3. **Never map an upstream `422` to a `200`.** The customer must see that nothing was ordered.
4. **Keep the method codes opaque** — fulfilment stores and never enumerates them (`services/fulfillment/src/main/java/shop/fulfillment/kernel/Order.java:26-27`, `Payment.java:6`), so renaming one
   is a configuration change here and nowhere else.
