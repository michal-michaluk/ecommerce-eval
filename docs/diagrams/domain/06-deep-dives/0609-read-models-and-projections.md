# 0609 — A read model is recomputed from one aggregate row, never joined at read time

**Zoom L4 — read models and projections.** A read model here is a table whose every column is derived from **one**
aggregate row — never assembled by a read-time join across a context boundary. Which transaction writes it differs by
service: fulfilment's `@EventListener` projections join the **writer's** transaction over the in-process bus, while
shopping's `BasketsProjection` has no listener at all and is called by the **reader** in the read's own transaction.
Two answers own no table: the pick workstation is derived per request, the parcel label is the carrier's stored bytes.

```mermaid
flowchart TD
  AGG["the aggregate: one JSONB snapshot row"]

  subgraph EVENT["event-fed, in the writer's transaction - fulfilment"]
    ADP["adapter: drain the buffer, write the row, then publish"]
    MC["ApplicationEventMulticaster"]
    H["projection @EventListener: find-or-create, recompute all, save"]
    RM["orders_list<br/>issue_dashboard + issue_dashboard_order<br/>customer_processing_state + customer_delivery_leg"]
    ADP --> MC --> H --> RM
  end

  subgraph SAME["called by the read path, one transaction - shopping"]
    CTL["BasketsController"] --> PRJ["BasketsProjection.summariesOf<br/>recorded, then read back"]
    PRJ --> SUM["basket_summary: one row per basket"]
  end

  subgraph NO_TABLE["no table of its own"]
    PW["pick-workstation: derived per read"]
    LBL["parcel_label: the carrier bytes, stored once"]
  end

  AGG --> ADP
  AGG -.->|"basketOf"| PRJ
  AGG --> PW
  RM --> G1["GET /orders, GET /issues, GET /processing/:id/state"]
  SUM --> G2["GET /baskets"]
  PW --> G3["GET /processing/:id/pick-workstation"]
  LBL --> G4["GET /processing/:id/documents/label"]
```

## The four read surfaces of fulfilment, and which of them own a table

| Surface | Endpoint | Tables | Written by |
|---|---|---|---|
| orders list | `GET /orders` | `orders_list` | `OrdersListProjection`, one `@EventListener` per event type |
| issue dashboard | `GET /issues` | `issue_dashboard`, `issue_dashboard_order` | `IssueDashboardProjection` |
| customer state | `GET /processing/{processingId}/state` | `customer_processing_state`, `customer_delivery_leg` | `CustomerStateProjection` |
| pick workstation | `GET /processing/{processingId}/pick-workstation` | **none** — derived on read | `PickWorkstation.of(processing, pickList)` |

`docs/system/07-write-path.md:35-38` · `services/fulfillment/src/main/java/shop/fulfillment/processing/PickWorkstation.java:43`

Two answers sit beside them. The label is a **document route**: the first print asks the carrier and stores the bytes,
every reprint serves those bytes and calls nobody (`services/fulfillment/src/main/java/shop/fulfillment/parcel/ParcelLabelProjection.java:29-42`).
The pick list is a calculation over the aggregate and one stock reading, made per request and never stored
(`docs/system/07-write-path.md:42-43`).

## Every table each service's changelog creates

| Service | Change-set | Tables it creates | Evidence |
|---|---|---|---|
| shopping | `0001-basket` | `basket` | `services/shopping/src/main/resources/db/changelog/0001-basket.yaml:10` |
| shopping | `0002-basket-summary` | `basket_summary` | `services/shopping/src/main/resources/db/changelog/0002-basket-summary.yaml:10` |
| shopping | `0003-checkout-process` | `checkout_process` | `services/shopping/src/main/resources/db/changelog/0003-checkout-process.yaml:12` |
| shopping | `0004-last-recipient` | `last_recipient` | `services/shopping/src/main/resources/db/changelog/0004-last-recipient.yaml:11` |
| both | master `0001-features-configuration` | `features_configuration` | `services/shopping/src/main/resources/db/db.changelog.yaml:8` |
| fulfilment | `0003-order-processing` | `order_processing` (the write model, not a read model) | `services/fulfillment/src/main/resources/db/changelog/0003-order-processing.yaml:21` |
| fulfilment | `0004-orders-list` | `orders_list` | `services/fulfillment/src/main/resources/db/changelog/0004-orders-list.yaml:11` |
| fulfilment | `0005-warehouse-state` | `warehouse_reservation`, `warehouse_stock_cursor` | `services/fulfillment/src/main/resources/db/changelog/0005-warehouse-state.yaml:10-42` |
| fulfilment | `0006-parcel` | `parcel`, `parcel_label` | `services/fulfillment/src/main/resources/db/changelog/0006-parcel.yaml:20-67` |
| fulfilment | `0007-customer-state` | `customer_processing_state`, `customer_delivery_leg` | `services/fulfillment/src/main/resources/db/changelog/0007-customer-state.yaml:10-79` |
| fulfilment | `0010-processing-reservation` | `processing_reservation` | `services/fulfillment/src/main/resources/db/changelog/0010-processing-reservation.yaml:11` |
| fulfilment | `0011-issue-dashboard` | `issue_dashboard`, `issue_dashboard_order` | `services/fulfillment/src/main/resources/db/changelog/0011-issue-dashboard.yaml:9-60` |

## The two pollers, and what each one refreshes

Both live in fulfilment and both default to `60s`: a poller publishes a fact, and a projection decides what to do with
it. Shopping has `@EnableScheduling` but no `@Scheduled` method — the basket moves its rows by pulling the offers inside
the request that answers (`services/shopping/src/main/java/shop/shopping/AppConfiguration.java:27`,
`docs/shopping/system/05-crosscutting.md:34-39`).

| Poller | Default | What it reads, and what it publishes | Who consumes it |
|---|---|---|---|
| `StockChangePollingIntegration.poll` | `60s` | the warehouse's stock-change page from a stored cursor → `StockChanged` | **nobody** — no projection subscribes |
| `CarrierPollingIntegration.poll` | `60s` | every parcel awaiting delivery → `DeliveryStateNotified` | `DeliveryStateListener` moves the process forward; `CustomerStateProjection` appends the leg |

`services/fulfillment/src/main/java/shop/fulfillment/processing/StockChangePollingIntegration.java:21` · `services/fulfillment/src/main/java/shop/fulfillment/processing/StockChangePollingIntegration.java:36-41` · `services/fulfillment/src/main/java/shop/fulfillment/parcel/CarrierPollingIntegration.java:14` · `services/fulfillment/src/main/java/shop/fulfillment/parcel/CarrierPollingIntegration.java:24-33` · `services/fulfillment/src/main/java/shop/fulfillment/processing/DeliveryStateListener.java:19-23` · `services/fulfillment/src/main/resources/application.yml:41` · `services/fulfillment/src/main/resources/application.yml:50` · `docs/system/09-event-index.md:17`

## Where shopping's projection departs from the playbook, on purpose

- It injects the **write model's** service — `services/shopping/src/main/java/shop/shopping/basket/BasketsProjection.java:23-29` —
  which `docs/arch/microservice-java-spring/projection.md:274` forbids, because the list contract is that a customer
  with no basket gets one, so the projection delegates that creation rather than reaching the row itself.
- It carries **no** `@EventListener` (`services/shopping/src/main/java/shop/shopping/basket/BasketsProjection.java:19-44`):
  the summary is recomputed by the read that needed it, and `recorded` skips the write when the row says the same thing.
- Fulfilment takes the opposite deal — everything arrives as an event, and no projection holds a `*Service` or another
  context's repository (`docs/system/03-crosscutting.md:84-87`).
