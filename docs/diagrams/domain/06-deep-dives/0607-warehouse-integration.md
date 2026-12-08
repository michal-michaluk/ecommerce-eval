# 0607 — InvenTree owns the stock; fulfilment keeps the identifiers and computes nothing

**Zoom L4 — the warehouse boundary.** Every stock number in this service is quoted, never derived: the claim **mints** a
reservation id per position and the warehouse answers to it, readiness books the goods out against those ids, and the only
durable trace is that identifier plus the warehouse objects it addresses — never a quantity computed here. There is no
cached quantity, no fallback quantity and no adapter at all without a token — a deployment with no warehouse answers
`WAREHOUSE_NOT_WIRED` instead of reserving nothing.

```mermaid
flowchart LR
  subgraph IN["inside the claim transaction"]
    STOCK["stockAt, then pick a location<br/>with enough free units"] --> RESERVE["WarehouseStock.reserve<br/>one call per position product"]
    RESERVE --> R1["processing_reservation<br/>reservation_id, product, location, quantity"]
    RESERVE --> R2["warehouse_reservation<br/>order_pk, allocation_pks"]
  end
  READY["POST …/readiness granted"] --> ISSUE["WarehouseStock.issue<br/>per un-issued reservation"]
  ISSUE --> R1
  ISSUE --> R2
  POLL["stock-change poll, 60s"] --> CURSOR["warehouse_stock_cursor<br/>one opaque watermark"]
  LIST["GET …/pick-list"] --> READ["stockAt only<br/>no reservation, nothing stored"]
```

## What fulfilment keeps, and what it refuses to keep

| Kept | Where | Evidence |
|---|---|---|
| `reservation_id` — minted by us, `RSV-` plus a UUID, never a warehouse id | `processing_reservation`, `warehouse_reservation` | `services/fulfillment/src/main/java/shop/fulfillment/processing/InvenTreeWarehouseClient.java:74-85` |
| `product_number`, `location`, `quantity` — the location the warehouse allocated from, the quantity the **order** asked for | `processing_reservation` | `services/fulfillment/src/main/java/shop/fulfillment/processing/ProcessingReservation.java:24-27`, `services/fulfillment/src/main/resources/db/changelog/0010-processing-reservation.yaml:10-45` |
| `order_pk`, `allocation_pks` — the warehouse-side objects `release` and `issue` address | `warehouse_reservation` | `services/fulfillment/src/main/resources/db/changelog/0005-warehouse-state.yaml:10-33` |
| goods-issue `issue_document` and `issue_date` | both tables | `services/fulfillment/src/main/java/shop/fulfillment/processing/ProcessingReservation.java:37-40` |
| the watermark of the stock read | `warehouse_stock_cursor` | `services/fulfillment/src/main/resources/db/changelog/0005-warehouse-state.yaml:35-55` |

The goods-issue number is **ours**: `issue` removes the stock and returns an `IssueNote` numbered with the reservation id,
because the warehouse's own operation is document-free
(`services/fulfillment/src/main/java/shop/fulfillment/processing/InvenTreeWarehouseClient.java:93-104`).
And the stock reading itself is never stored — the pick list asks again on every read
(`services/fulfillment/src/main/java/shop/fulfillment/processing/PickListProjection.java:41-62`,
`docs/business/03-business-rules.md:153-156`); the scan touches no warehouse operation at all
(`services/fulfillment/src/main/java/shop/fulfillment/processing/ProcessingService.java:34-40`).

## No token, no adapter, no reservation

| Situation | What happens | Evidence |
|---|---|---|
| the bean | the adapter exists only when `fulfillment.warehouse.token` is set; the URL and token are absent from the file on purpose | `services/fulfillment/src/main/java/shop/fulfillment/processing/InvenTreeWarehouseIntegration.java:17-23`, `services/fulfillment/src/main/resources/application.yml:28-31` |
| the consumers that must answer — reservations, pick list, goods issue | each holds `Optional<WarehouseStock>` and unwraps it late, so the refusal is theirs to raise | `services/fulfillment/src/main/java/shop/fulfillment/processing/WarehouseReservationsIntegration.java:12-22` |
| a claim | `WAREHOUSE_NOT_WIRED`, the whole claim transaction rolls back — no claim without an allocation | `services/fulfillment/src/main/java/shop/fulfillment/processing/WarehouseReservationsIntegration.java:30-33` |
| reading the pick list | `WAREHOUSE_NOT_WIRED` — no list, never a list from stale stock | `services/fulfillment/src/main/java/shop/fulfillment/processing/PickListProjection.java:82-85` |
| readiness | `WAREHOUSE_NOT_WIRED` — the order is not marked ready without the goods leaving the books | `services/fulfillment/src/main/java/shop/fulfillment/processing/WarehouseGoodsIssueIntegration.java:35-38` |
| a shelf that cannot cover the position | `STOCK_OBSERVATION_MISSING` before anything is reserved | `services/fulfillment/src/main/java/shop/fulfillment/processing/WarehouseReservations.java:49-56` |
| a replayed readiness | already-issued reservations are filtered out, so the goods leave once | `services/fulfillment/src/main/java/shop/fulfillment/processing/WarehouseGoodsIssueIntegration.java:24-33` |
| the two pollers | both use `ifPresent`, so with no adapter they silently do nothing — no leg, no stock change, no cursor move, and no refusal either | `services/fulfillment/src/main/java/shop/fulfillment/processing/StockChangePollingIntegration.java:39-41`, `services/fulfillment/src/main/java/shop/fulfillment/parcel/CarrierPollingIntegration.java:27-29` |

## The stock read polls, because the warehouse cannot call us

| Fact | Value | Evidence |
|---|---|---|
| cadence | `fulfillment.warehouse.poll-interval`, default `60s`, first read after the same delay | `services/fulfillment/src/main/resources/application.yml:47-50`, `services/fulfillment/src/main/java/shop/fulfillment/processing/StockChangePollingIntegration.java:36-41` |
| mechanism | `stockChanges(watermark)` → page of observations → cursor advanced to `nextCursor` | `services/fulfillment/src/main/java/shop/fulfillment/processing/StockChangePollingIntegration.java:43-51` |
| why a read and not a subscription | the warehouse offers no outbound notification this system can rely on | `docs/specs/fulfillment/13-warehouse-port.md:63-75` |
| the event nobody wants | `StockChanged` is published and consumed by nothing; the pick list is computed on read | `docs/system/09-event-index.md:29-30`, `docs/system/14-gaps.md:20` |
| a failed poll | no event, cursor unchanged, the same window is read again | `docs/system/12-operating-notes.md:16-19` |
| two replicas | the cursor has no lock, so correctness rests on one replica | `docs/system/12-operating-notes.md:21-24`, `docs/system/14-gaps.md:21` |

## An issue reported mid-pick: the hold does not touch the reservation

```mermaid
sequenceDiagram
  autonumber
  participant EMP as Assigned employee
  participant PROC as OrderFulfillmentProcess
  participant RES as processing_reservation
  participant RES2 as WarehouseStock
  EMP->>PROC: POST /processing/{id}/issues (LOST, product)
  PROC->>PROC: HoldDecision H1 GRANT, heldState := picking, state := onHold
  Note over RES: untouched - nothing releases, nothing re-reserves
  EMP->>PROC: POST /packing, POST /readiness while held
  PROC-->>EMP: 409 ON_HOLD, 409 NOT_READY onHold - goods issue never called
  EMP->>PROC: POST /hold/resume closedIssueIds
  PROC->>PROC: state := picking, issues closed
  EMP->>PROC: POST /readiness
  PROC->>RES2: issue per reservation still un-issued
  RES2-->>RES: issue_document, issue_date written
```

| Question | Answer | Evidence |
|---|---|---|
| does the hold release the allocation? | no — `reportIssue` writes the issue and the state, nothing else | `services/fulfillment/src/main/java/shop/fulfillment/processing/OrderFulfillmentProcess.java:90-100`, `services/fulfillment/src/main/java/shop/fulfillment/processing/ProcessingService.java:57-62` |
| is `release` ever called on purpose? | only as compensation for a failed claim; it has no path of its own | `services/fulfillment/src/main/java/shop/fulfillment/processing/WarehouseReservationsIntegration.java:41-54`, `docs/business/03-business-rules.md:103-104` |
| so what holds the stock? | the warehouse allocation itself, with no TTL — an abandoned reservation eats `available` for ever | `docs/specs/fulfillment/13-warehouse-port.md:87-96`, `docs/specs/fulfillment/13-warehouse-port.md:165-167` |
| can the goods issue fire while held? | no: readiness is refused `onHold` before any effect runs | `services/fulfillment/src/main/java/shop/fulfillment/processing/ReadyForDeliveryDecision.java:40`, `services/fulfillment/src/main/java/shop/fulfillment/processing/ReadyForDeliveryDecision.java:60` |
| after the resume | the same reservation ids are issued once; a second readiness finds them issued and skips them | `services/fulfillment/src/main/java/shop/fulfillment/processing/WarehouseGoodsIssueIntegration.java:24-33` |
