# 0611 — The schema is reached change-set by change-set, and its constraints are the last word on five domain rules

**Zoom L4 — data model and migrations.** Hibernate never owns this schema: both services run `ddl-auto: none` over a
Liquibase master changelog that includes one file per bounded context. The shape that follows is uniform — **one JSONB
document per aggregate row**, plus the few columns a query filters on without opening it, plus separate tables where a
read model needs its own row. Five objects in that schema are not plumbing: they are constraints the application also
asserts, and the constraint is what refuses the write the application's check could not see.

```mermaid
flowchart TD
  M["master db.changelog.yaml: one include per change file"]
  M --> S["shopping db.changelog.yaml"]
  M --> F["fulfilment db.changelog.yaml"]
  S --> S1["0001-basket: basket"]
  S --> S2["0002-basket-summary: basket_summary"]
  S --> S3["0003-checkout-process: checkout_process"]
  S --> S4["0004-last-recipient: last_recipient"]
  F --> F1["0003-order-processing: order_processing"]
  F --> F2["0004-orders-list: orders_list"]
  F --> F3["0005-warehouse-state: warehouse_reservation, warehouse_stock_cursor"]
  F --> F4["0006-parcel: parcel, parcel_label"]
  F --> F5["0007-customer-state: customer_processing_state, customer_delivery_leg"]
  F --> F6["0009-processing-issues: issue_id_seq, no table"]
  F --> F7["0010-processing-reservation: processing_reservation"]
  F --> F8["0011-issue-dashboard: issue_dashboard, issue_dashboard_order"]
  F --> F9["0008, 0012, 0013, 0014, 0015: later files that ALTER a table, never create one"]
  S1 --> K1["unique index basket_active_customer_idx<br/>one ACTIVE basket per customer"]
  F1 --> K2["unique index order_processing_order_hash_idx<br/>one order per hash, so two racing intakes cannot both insert"]
```

## Every change-set that created a table

| Service | Change file | Tables it creates | Evidence |
|---|---|---|---|
| shopping | `0001-basket` | `basket` | `services/shopping/src/main/resources/db/changelog/0001-basket.yaml:10` |
| shopping | `0002-basket-summary` | `basket_summary` | `services/shopping/src/main/resources/db/changelog/0002-basket-summary.yaml:10` |
| shopping | `0003-checkout-process` | `checkout_process` | `services/shopping/src/main/resources/db/changelog/0003-checkout-process.yaml:12` |
| shopping | `0004-last-recipient` | `last_recipient` | `services/shopping/src/main/resources/db/changelog/0004-last-recipient.yaml:11` |
| both | master `0001-features-configuration` | `features_configuration` | `services/shopping/src/main/resources/db/db.changelog.yaml:8` |
| fulfilment | `0003-order-processing` | `order_processing` | `services/fulfillment/src/main/resources/db/changelog/0003-order-processing.yaml:21` |
| fulfilment | `0004-orders-list` | `orders_list` | `services/fulfillment/src/main/resources/db/changelog/0004-orders-list.yaml:11` |
| fulfilment | `0005-warehouse-state` | `warehouse_reservation`, `warehouse_stock_cursor` | `services/fulfillment/src/main/resources/db/changelog/0005-warehouse-state.yaml:10-42` |
| fulfilment | `0006-parcel` | `parcel`, `parcel_label` | `services/fulfillment/src/main/resources/db/changelog/0006-parcel.yaml:20-67` |
| fulfilment | `0007-customer-state` | `customer_processing_state`, `customer_delivery_leg` | `services/fulfillment/src/main/resources/db/changelog/0007-customer-state.yaml:10-79` |
| fulfilment | `0010-processing-reservation` | `processing_reservation` | `services/fulfillment/src/main/resources/db/changelog/0010-processing-reservation.yaml:11` |
| fulfilment | `0011-issue-dashboard` | `issue_dashboard`, `issue_dashboard_order` | `services/fulfillment/src/main/resources/db/changelog/0011-issue-dashboard.yaml:9-60` |

`0009-processing-issues` creates no table — only `issue_id_seq`, for the reason `0003` creates `order_processing_id_seq`:
two requests arrive at once and only a sequence gives each its own number. Its own stated case is two *employees*
reporting at once, not two intakes (`services/fulfillment/src/main/resources/db/changelog/0009-processing-issues.yaml:3-12`).

## The unique index on the order hash is a domain rule, not an optimisation

`order_processing.order_hash` is declared `nullable: false`
(`services/fulfillment/src/main/resources/db/changelog/0003-order-processing.yaml:36-40`), and a second change adds
`CREATE UNIQUE INDEX order_processing_order_hash_idx ON order_processing (order_hash)`
(`services/fulfillment/src/main/resources/db/changelog/0003-order-processing.yaml:46-50`). What it enforces is a
statement about the domain: **one order per hash, ever**. `OrderIntakeService` reads by that hash first and throws
`ORDER_HASH_CONFLICT` when the digest disagrees
(`services/fulfillment/src/main/java/shop/fulfillment/processing/OrderIntakeService.java:19-32`), and the advice maps
that constant to `409` (`services/fulfillment/src/main/java/shop/fulfillment/FulfillmentErrorAdvice.java:37`) — but a
check-then-insert loses a race, and the index is what refuses the second insert.

| Object | The rule it enforces | Evidence |
|---|---|---|
| `order_processing_order_hash_idx`, unique on `order_hash` | one order per hash, ever | `services/fulfillment/src/main/resources/db/changelog/0003-order-processing.yaml:46-50` |
| `basket_active_customer_idx`, a **partial** unique index on `customer_id where active` | one *active* basket per customer, while archived baskets stay storable | `services/shopping/src/main/resources/db/changelog/0001-basket.yaml:44-47` |
| `checkout_process_pkey` on `basket_id` | one checkout per basket, ever | `services/shopping/src/main/resources/db/changelog/0003-checkout-process.yaml:14-20` |
| `last_recipient_pkey` on `customer_id` | one last recipient per customer | `services/shopping/src/main/resources/db/changelog/0004-last-recipient.yaml:10-19` |
| `order_processing_parcel_idx`, **unique** on `parcel_id` | one parcel per order; a split is refused earlier, as `PARCEL_SPLIT_UNSUPPORTED` (`services/fulfillment/src/main/java/shop/fulfillment/parcel/ParcelEditor.java:93-97`) | `services/fulfillment/src/main/resources/db/changelog/0008-order-processing-parcel.yaml:16-22` |

## The document plus the columns beside it

One row per aggregate, its snapshot in a single `jsonb` column, and beside it the columns a query filters on
(`docs/arch/microservice-java-spring/persistence-adapters.md:39`). The reason is the query mechanism, not PostgreSQL —
`jsonb` is indexable — but a Spring Data **derived query** cannot address a field inside the document, so the filter
columns are lifted out (`docs/arch/microservice-java-spring/projection.md:42-43`).

| Row | JSONB columns | Plain columns a query filters on |
|---|---|---|
| `basket` / `basket_summary` | `snapshot` / `summary` | `basket_id`, `customer_id`, `active`, `version` |
| `checkout_process` | `handover`, `delivery`, `recipient`, `order_body` | `state`, `revision`, `content_digest`, `checkout_id`, `order_hash`, `placed_at`, `paid_total`, `processing_id`, `fulfilment_state` |
| `order_processing` | `snapshot` | `processing_id`, `order_hash`, `parcel_id`, `version` |

`services/shopping/src/main/resources/db/changelog/0003-checkout-process.yaml:12-70` · `services/fulfillment/src/main/resources/db/changelog/0003-order-processing.yaml:21-45` · `services/fulfillment/src/main/resources/db/changelog/0008-order-processing-parcel.yaml:10-22`

Consequence: `checkout_process` holds **no** guard verdict column — the guard is recomputed on every read while the
checkout is `open` and is never stored (`services/shopping/src/main/resources/db/changelog/0003-checkout-process.yaml:3-6`).

## Nothing is reached through `ddl-auto`

- `ddl-auto: none` in both services (`services/shopping/src/main/resources/application.yml:15`,
  `services/fulfillment/src/main/resources/application.yml:8`); the schema comes from the Liquibase master named in
  `services/shopping/src/main/resources/application.yml:19-20`.
- the JSONB mapper is declared once per service, not per entity (`services/shopping/src/main/resources/application.yml:17-18`).
- both masters still carry the scaffold's second change-set, a tag and nothing else (`services/fulfillment/src/main/resources/db/db.changelog.yaml:22-27`) — hence the first real file starts at `0003` in fulfilment, `0001` in shopping.
