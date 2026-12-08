# 0605 — Seven states, eight writers, and only the claim is exclusive

**Zoom L4 — processing states and claims.** Seven states, **eight** writers, none of them a read: `POST /orders`, six
processing routes, and one in-process listener that applies the carrier's last leg. The claim is the one *exclusive*
command — `AssignmentGuard` refuses a second holder instead of queueing him — and it carries the warehouse reservation
inside its own transaction.

```mermaid
flowchart LR
  TOKEN["token subject<br/>the only actor value"] --> ROUTE["POST /processing/{id}/..."]
  ROUTE --> TX["service, @Transactional"]
  TX --> AGG["OrderFulfillmentProcess<br/>the only writer of state"]
  AGG --> GUARD{"guard or decision<br/>first match wins"}
  GUARD -->|"Grant"| WRITE["state := ... and one domain event"]
  GUARD -->|"NoOp"| SAME["no write, no event<br/>200 with the current state"]
  GUARD -->|"Refuse"| REFUSED["FulfillmentException<br/>409 with the reason's own name"]
  WRITE --> SAVE["repository: drain events, write, publish"]
```

## The seven edges, and who may walk them

| Edge | Writer | Guard that can refuse it | Replayed command |
|---|---|---|---|
| `pending → assigned` | `assignTo` | `AssignmentGuard` DT-07-2/3/5/6 | `200` (DT-07-4) |
| `assigned → picking` | `pick`, first accepted position | `ensureWorkIsInHand` | `200`, position unchanged |
| `→ packed` | `pack`, when `positionsAllPacked()` | `ensurePackable` | `200`, position unchanged |
| `packed → readyForDelivery` | `markReady` | `ReadyForDeliveryDecision` | `200`, no second collection |
| `readyForDelivery → delivered` | `applyDeliveryState`, when `leg == L6` and the order is `readyForDelivery` | no route — a poll listener, so no status | a repeated leg is a no-op |
| `picking`/`packed → onHold` | `reportIssue` | `HoldDecision` H3/H4 | `201`, issue, no second hold |
| `onHold → heldState` | `resume` | `HoldDecision` H6 | H7 no-op |

Code: `services/fulfillment/src/main/java/shop/fulfillment/processing/OrderFulfillmentProcess.java:46-54`, `:56-64`, `:66-75`, `:77-88`, `:111-117`, `:196-211`; states
`services/fulfillment/src/main/java/shop/fulfillment/kernel/ProcessingState.java:4-30`; routes `services/fulfillment/src/main/java/shop/fulfillment/processing/ProcessingCommandController.java:41-72`; the
listener edge `services/fulfillment/src/main/java/shop/fulfillment/processing/DeliveryStateListener.java:19-30`; no read writes state `docs/system/07-write-path.md:7-11`.
Creation is the intake, and it is covered by the last section.

`packing` and `readiness` answer two questions — "is every unit in the box" (per position, deriving `packed`,
`services/fulfillment/src/main/java/shop/fulfillment/kernel/ProcessingState.java:16-18`) and "may the order leave, and who is told" (`ReadyForDeliveryDecision`, then
collection plus goods issue, `services/fulfillment/src/main/java/shop/fulfillment/processing/ProcessingService.java:72-78`).

## Two employees, one order: the guard refuses, the row version separates

| Claim by | Verdict | Wire |
|---|---|---|
| nobody holds it, caller present | `DT_07_1` Grant — assignee set, `assigned` | `201` |
| caller is null | `DT_07_2` Refuse `ACTOR` | `409 ACTOR` |
| another employee holds a position state | `DT_07_3` Refuse `ALREADY_ASSIGNED` | `409 ALREADY_ASSIGNED` |
| the holder re-claims | `DT_07_4` NoOp — no write, no event | `200` |
| `readyForDelivery` / `delivered` | `DT_07_5` / `DT_07_6` Refuse | `409 PAST_PICKING` / `409 CLOSED` |

`services/fulfillment/src/main/java/shop/fulfillment/processing/AssignmentGuard.java:21-64`, `services/fulfillment/src/main/java/shop/fulfillment/processing/AssignmentController.java:31-37`. The wire code is the refused
reason's own constant name (`services/fulfillment/src/main/java/shop/fulfillment/FulfillmentErrorAdvice.java:87-93`), so `DT_07_2` answers `ACTOR`, not the
`ACTOR_NOT_ALLOWED` that `docs/specs/fulfillment/11-fulfillment-http-api.md:96` derives — that code belongs to a caller who
does not hold the order (`services/fulfillment/src/main/java/shop/fulfillment/FulfillmentErrorAdvice.java:38`).

The guard decides on the state the transaction **loaded**, so it serialises nothing itself: two claims in the same
millisecond both read `pending` and both get a Grant. The row's `@Version` separates them at flush
(`services/fulfillment/src/main/java/shop/fulfillment/processing/DocumentOrderProcessingRepository.java:110-124`,
`services/fulfillment/src/main/resources/db/changelog/0003-order-processing.yaml:30-35`) and that failure is **unmapped** —
the only handler is for `FulfillmentException` (`services/fulfillment/src/main/java/shop/fulfillment/FulfillmentErrorAdvice.java:30-44`), so the loser sees the framework's
default `500`, not a `409`, with its allocations released by `ReleaseOnFailure`
(`services/fulfillment/src/main/java/shop/fulfillment/processing/WarehouseReservationsIntegration.java:35-54`). `409` answers a *later* claim, never a simultaneous one,
and never clears an existing holder (`docs/business/03-business-rules.md:90-91`).

## The reservation rides inside the claim command

```mermaid
flowchart TD
  CLAIM["POST …/assignment"] --> DECIDE["AssignmentGuard.decide"]
  DECIDE -->|Grant| ASSIGN["assignTo + save<br/>state := assigned"]
  ASSIGN --> RESERVE["WarehouseReservationsIntegration.reserveClaim"]
  RESERVE --> EACH["one reserve per position product<br/>location chosen from stockAt"]
  EACH --> RECORD["processing_reservation rows<br/>same transaction"]
  RECORD --> OK["commit: claim and allocation stand together"]
  EACH -->|"any position fails"| UNDO["releaseAll of what was taken"]
  OK -->|"ends uncommitted"| UNDO
  UNDO --> NOTHING["no stock allocated<br/>to an order nobody holds"]
```

`services/fulfillment/src/main/java/shop/fulfillment/processing/AssignmentService.java:34-47` assigns and reserves in one `@Transactional` method (`:9`); `reserveEvery`
releases what it took when a later position fails (`services/fulfillment/src/main/java/shop/fulfillment/processing/WarehouseReservations.java:28-40`) and `ReleaseOnFailure`
compensates a rollback (`services/fulfillment/src/main/java/shop/fulfillment/processing/WarehouseReservationsIntegration.java:35-54`). A re-claim is a no-op, so the
allocation never repeats and `release` has no other caller (`docs/business/03-business-rules.md:99-105`).

## `POST /orders` is a replay, and the schema is what makes it one

| Step | Fact | Evidence |
|---|---|---|
| lookup | found by `order_hash` and answered instead of opening a second process | `services/fulfillment/src/main/java/shop/fulfillment/processing/OrderIntakeService.java:19-24` |
| same content | digest equality → `200`, `duplicate: true`, same `processingId`; another digest under that hash → `409 ORDER_HASH_CONFLICT` | `services/fulfillment/src/main/java/shop/fulfillment/processing/OrderIntakeService.java:26-31`, `services/fulfillment/src/main/java/shop/fulfillment/FulfillmentErrorAdvice.java:37` |
| two deliveries racing | the unique index on `order_hash` allows one row | `services/fulfillment/src/main/resources/db/changelog/0003-order-processing.yaml:46-50` |
| the answer | `201` when it created, `200` when it replayed | `services/fulfillment/src/main/java/shop/fulfillment/processing/OrderIntakeController.java:28-33` |
