# 0604 — Five conditions judged at once, and a freeze that turns an order into a fact

**Zoom L4 — the checkout guard and the order.** The guard is a pure function of the state the checkout holds: five
conditions in one pass, no early exit, and an answer that is either `allowed` carrying nothing or the **ordered**
subset of five reason codes beside the payload paths behind the two conditions that have fields. No column holds a
verdict — the next read recomputes it — and `allowed` is what lets the confirm freeze an order: body, identity, instant
and the confirmed amount land on the row together, and a retry re-sends that same order instead of composing a new one.

```mermaid
flowchart TD
  ST["GuardState<br/>lines · delivery · feasibility · recipient · invoicing"]
  C["C1 delivery chosen · C2 method feasible · C3 recipient complete<br/>C4 invoicing complete · C5 every line orderable"]
  ST --> C
  C --> V{"reasons[] empty?"}
  V -->|"yes"| OK["allowed — carries nothing"]
  V -->|"no"| NO["refused — codes in C1 to C5 order<br/>missing[] names the C3 and C4 fields"]
  NO --> OPEN["state stays open<br/>nothing frozen, nothing archived"]
  OK --> FR["freeze: orderBody · orderHash · placedAt · paidTotal"]
  FR --> CONF["state confirmed"]
```

## The five conditions, and the one that is not applicable

```java
if (state.delivery() == null) { reasons.add(GuardReason.DELIVERY_NOT_CHOSEN); }
```

`services/shopping/src/main/java/shop/shopping/checkout/CheckoutGuard.java:33-53`

| Rule | Met when | Code when unmet | Read from |
|---|---|---|---|
| C1 | a delivery choice exists | `DELIVERY_NOT_CHOSEN` | the checkout's stored choice — `services/shopping/src/main/java/shop/shopping/checkout/CheckoutGuard.java:37-39` |
| C2 | the chosen `methodCode` is answered feasible **for this content** | `DELIVERY_METHOD_NOT_FEASIBLE` | the policy's verdicts, and **not evaluated at all** without a choice — `services/shopping/src/main/java/shop/shopping/checkout/CheckoutGuard.java:40-42`, `services/shopping/src/main/java/shop/shopping/checkout/CheckoutGuard.java:55-61` |
| C3 | name, phone, and four address components are all non-blank | `RECIPIENT_MISSING` | the stored recipient — `services/shopping/src/main/java/shop/shopping/checkout/CheckoutGuard.java:63-77` |
| C4 | no invoice wanted, or `buyerName` and `nip` both non-blank | `INVOICING_DATA_INCOMPLETE` | the recipient's invoicing half — `services/shopping/src/main/java/shop/shopping/checkout/CheckoutGuard.java:79-88` |
| C5 | every repriced line is orderable | `OFFER_DETAILS_MISSING` | the re-pricing's lines, not the handover's — `services/shopping/src/main/java/shop/shopping/checkout/CheckoutGuard.java:90-94` |

Three properties come from the type, not the prose: the codes are exactly five in one wire order
(`services/shopping/src/main/java/shop/shopping/checkout/GuardReason.java:7-22`); a refusal may not repeat a code, list
one out of order, or name one outside that list (`services/shopping/src/main/java/shop/shopping/checkout/GuardVerdict.java:30-39`);
and `missing[]` appears **if and only if** C3 or C4 refused
(`services/shopping/src/main/java/shop/shopping/checkout/GuardVerdict.java:41-48`). An `allowed` verdict that carried a
reason cannot be constructed (`services/shopping/src/main/java/shop/shopping/checkout/GuardVerdict.java:12-17`).

## The verdict is judged, reported and thrown away

| Fact | Evidence |
|---|---|
| the aggregate has no verdict field — `CheckoutProcess` is identity, handover, state, delivery, recipient, freeze, fulfilment | `services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcess.java:11-24` |
| every read recomputes it; once an order exists the read answers allowed, because an order exists | `services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:245-250` |
| a refusal raises no exception; it is answered as `422 CHECKOUT_NOT_READY` with `reasons[]` and `missing[]` | `services/shopping/src/main/java/shop/shopping/checkout/CheckoutController.java:55`, `services/shopping/src/main/java/shop/shopping/checkout/CheckoutController.java:85-94` |
| the confirm decides, then freezes; a refusal never reaches the freeze | `services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:100-109` |

That is why a read is free of writes: `docs/shopping/system/02-architecture.md:107-108`,
`docs/shopping/business/02-glossary.md:209-213`.

## The freeze: body, identity, instant, the confirmed amount

| What is frozen | Where it comes from | Evidence |
|---|---|---|
| `orderBody` | the composed `Order` serialised once; it is what a retry reads back | `services/shopping/src/main/java/shop/shopping/checkout/DocumentOrderBodyRepository.java:11-17` |
| `orderHash` | `sha256:` over the versioned canonical form, **content and instant together**; absent ⇒ minted once on construction | `services/shopping/src/main/java/shop/shopping/order/Order.java:28-32`, `services/shopping/src/main/java/shop/shopping/order/Order.java:44`, `services/shopping/src/main/java/shop/shopping/order/Order.java:74-88` |
| `placedAt` | the instant the guarded action passed, truncated to microseconds so the digest is stable | `services/shopping/src/main/java/shop/shopping/order/Order.java:42` |
| `paidTotal` | the amount the payment confirmation answered, compared to the total in fine units, exactly | `services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:359-366` |
| the four land in one transition, and only from `open` | `confirm` returns on any other state | `services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessEditor.java:71-84` |

A retry never recomposes: `confirm` in `confirmed` reads the **stored** body back and posts that — same `orderHash`,
same `placedAt`, same content (`services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:120-129`)
— and fulfilment answers `200` with the **same** `processingId`, because same hash plus same content is a duplicate, not
a second order (`docs/specs/checkout/12-order-handover.md:137-138`,
`services/shopping/src/main/java/shop/shopping/checkout/FulfilmentOrderIntakeClient.java:35`,
`services/shopping/src/main/java/shop/shopping/checkout/FulfilmentOrderIntakeClient.java:141-147`). The order carries no
money: `OrderComposition` reads lines, delivery, the payment **method** and invoicing, and nothing else —
`services/shopping/src/main/java/shop/shopping/checkout/OrderComposition.java:23-25`.

## A closed state set, one back-edge, and a re-price that reports

```mermaid
stateDiagram-v2
  [*] --> open
  open --> confirmed: confirm passes the guard and the payment
  confirmed --> confirmed: FULFILMENT_UNAVAILABLE — only an identical retry
  confirmed --> ordered: fulfilment answers 201 or 200
  confirmed --> open: FULFILMENT_REFUSED — definite, the four frozen columns are cleared
  ordered --> [*]
```

| Fact | Evidence |
|---|---|
| the state set is `open`, `confirmed`, `ordered` — nothing else exists | `services/shopping/src/main/java/shop/shopping/checkout/CheckoutState.java:3-7` |
| `confirmed → open` only on `FULFILMENT_REFUSED`; `FULFILMENT_UNAVAILABLE` leaves the row frozen, any other error is rethrown | `services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:141-149` |
| release clears all four columns and nothing else | `services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessEditor.java:98-108` |
| `ordered` is terminal: a repeat answers the stored receipt, and archives the basket once | `services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:94-97`, `services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessEditor.java:86-96` |

Re-pricing reports three movements and never refuses — the direction carries the sign because an amount cannot go
negative (`services/shopping/src/main/java/shop/shopping/checkout/CheckoutRepricing.java:95-100`,
`services/shopping/src/main/java/shop/shopping/checkout/Difference.java:33-42`). The refusal is a different step: a total
that moved since the customer saw it is `PRICE_CHANGED` at the confirm, before the guard is asked
(`services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:331-337`,
`docs/shopping/business/02-glossary.md:202-206`).
