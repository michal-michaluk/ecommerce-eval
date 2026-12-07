# 06 — Inside fulfilment: one aggregate that must stay one, five slices around it

**Zoom L3 — fulfilment.** One bounded context, one deployable, 128 source files, 11 tables. The cut is forced by
an event, not by taste: **a scan is what registers the parcel**, so the registration must happen inside the scan's
own transaction, which is why the order's process and the parcel's registration share one aggregate while the
parcel keeps its own repository, table and rules.

```mermaid
flowchart TB
  subgraph F["shop.fulfillment — one container, one schema"]
    direction TB
    KERNEL["kernel — 44 files<br/>Order · ProcessingState · Payment · Address<br/>parcel identity · issues · domain events<br/>CarrierPort · WarehousePort · Parcels"]
    PROC["processing — 48 files<br/>OrderFulfillmentProcess (the aggregate)<br/>+ 3 decisions · pick list · 7 states"]
    PARCEL["parcel — 12 files<br/>Parcel, ParcelEditor, carrier adapter<br/>status poller, label"]
    ORDERS["orders — 4<br/>OrdersListProjection"]
    CUST["customer — 4<br/>CustomerStateProjection<br/>+ delivery legs"]
    ISSUES["issues — 4<br/>IssueDashboardProjection<br/>read-only"]
  end

  EMP(["Warehouse employee<br/>fulfillment-employee"])
  RES(["Issue resolver<br/>fulfillment-resolver"])
  CUS(["Customer<br/>fulfillment-customer"])
  INV["InvenTree — stock truth"]
  CAR["Carrier — identity, label, legs"]

  EMP -->|"POST /processing/{id}/assignment<br/>positions · packing · readiness"| PROC
  RES -->|"GET /issues<br/>POST …/hold/resume"| PROC
  CUS -->|"GET …/state"| CUST
  PROC -->|"P: WarehousePort<br/>reserve · confirm · goods issue"| INV
  PROC -->|"P: Parcels (kernel port)"| PARCEL
  PARCEL -->|"P: CarrierPort<br/>register · label · legs"| CAR
  PARCEL -- "E: delivery state" --> KERNEL
  KERNEL -- "E: DeliveryStateListener sets the last leg" --> PROC
  PROC -- "E: snapshot per changed write" --> ORDERS
  PROC -- "E: snapshot per changed write" --> CUST
  PROC -- "E: snapshot per changed write" --> ISSUES
```

## The acyclic graph, and what breaks the cycle

The two write slices cannot import one another, so the seam is a **kernel port**:

- `processing` asks `kernel.Parcels` for a parcel identity and a collection request and never sees a parcel type
  (`services/fulfillment/src/main/java/shop/fulfillment/kernel/Parcels.java:5-7`).
- the reverse edge — a carrier leg reaching the order so the last leg closes it — travels as a **domain event**
  consumed inside the same process (`services/fulfillment/src/main/java/shop/fulfillment/processing/DeliveryStateListener.java:19-26`).

That is why the package graph stays acyclic while the *process* is genuinely two-way.

## The seven states, and every one of them a command

```mermaid
stateDiagram-v2
  [*] --> pending: POST /orders
  pending --> assigned: POST /processing/{id}/assignment — exclusive claim, reservation inside it
  assigned --> picking: first accepted position scan — registers the parcel
  picking --> packed: POST /processing/{id}/packing
  packed --> readyForDelivery: POST /processing/{id}/readiness
  readyForDelivery --> delivered: the last carrier leg
  picking --> onHold: POST /processing/{id}/issues — first issue only
  packed --> onHold: POST …/issues — first issue only
  onHold --> picking: POST …/hold/resume, every issue closed (heldState)
  onHold --> packed: POST …/hold/resume, every issue closed (heldState)
  delivered --> [*]
  note right of onHold: an issue reported in pending or assigned is refused — NOT_STARTED
```

| Property | Value | Evidence |
|---|---|---|
| the state set | `pending`, `assigned`, `picking`, `packed`, `on hold`, `ready for delivery`, `delivered` — 7 | `services/fulfillment/src/main/java/shop/fulfillment/kernel/ProcessingState.java:4-10` |
| who writes a state | only a command; no read writes a state | `docs/system/01-purpose-and-scope.md:34-35` |
| exclusivity of a claim | one employee claims an order; a second claim is answered `409 ALREADY_ASSIGNED` | `docs/specs/fulfillment/11-fulfillment-http-api.md:95` |
| hold | granted from `picking` or `packed` only (`firstIssue`), refused before picking (`NOT_STARTED`); resume records the closed issues as a fact, refuses `409 ISSUES_REMAIN` while any is open, and restores `heldState` | `services/fulfillment/src/main/java/shop/fulfillment/processing/HoldDecision.java:61-74`, `services/fulfillment/src/main/java/shop/fulfillment/processing/OrderFulfillmentProcess.java:196-211`, `docs/specs/fulfillment/spec.md:81-82` |
| one parcel | `Parcel.ofTotal = 1`, `sequence.index = 1`; a split registration is refused, not approximated | `docs/specs/fulfillment/spec.md:84` |

## What each slice is, in the numbers the docs claim

| Package | Kind | Files | Visibility rule | Tables it owns |
|---|---|---|---|---|
| `kernel` | the immutable vocabulary every slice reads | 44 | every file declares a public top-level type | — |
| `processing` | the process aggregate, its three decisions, the pick list, its repositories (order, reservation, warehouse cursor) | 48 | **no** public top-level type | `order_processing`, `processing_reservation`, `warehouse_reservation`, `warehouse_stock_cursor` |
| `parcel` | the parcel aggregate, carrier adapter, status poller, label route | 12 | **no** public top-level type | `parcel`, `parcel_label` |
| `orders` | the orders list read model and its route | 4 | **no** public top-level type | `orders_list` |
| `issues` | the resolver's dashboard, read-only | 4 | **no** public top-level type | `issue_dashboard`, `issue_dashboard_order` |
| `customer` | the customer's state view, with delivery legs | 4 | **no** public top-level type | `customer_processing_state`, `customer_delivery_leg` |

Evidence: `docs/system/02-architecture.md:26-40`; one line per table from the changesets — `services/fulfillment/src/main/resources/db/changelog/0003-order-processing.yaml:1` (`order_processing`), `services/fulfillment/src/main/resources/db/changelog/0005-warehouse-state.yaml:1` (`warehouse_reservation`, `warehouse_stock_cursor`), `services/fulfillment/src/main/resources/db/changelog/0006-parcel.yaml:1` (`parcel`, `parcel_label`), `services/fulfillment/src/main/resources/db/changelog/0007-customer-state.yaml:1` (`customer_processing_state`, `customer_delivery_leg`), `services/fulfillment/src/main/resources/db/changelog/0010-processing-reservation.yaml:1`, `services/fulfillment/src/main/resources/db/changelog/0011-issue-dashboard.yaml:1`.

## Where the warehouse sits in the domain

The warehouse is **not** an actor and not a context: it owns stock truth and allocation, and fulfilment stores only
the identifiers it answered with — never a quantity it computed.

```mermaid
flowchart LR
  CLAIM["POST …/assignment<br/>(the claim)"] -->|"reserve"| INV["InvenTree"]
  INV -->|"reservation ids"| RES["processing_reservation<br/>warehouse_reservation"]
  SCAN["POST …/positions/{productNumber}"] -->|"observe"| INV
  INV -->|"stock observations"| W["processing_reservation"]
  READY["POST …/readiness"] -->|"goods issue"| INV
  INV -->|"document number"| W
  POLL["stock-change poller<br/>60 s default"] --> INV
```

- the reservation rides on the granted claim, inside the same command: `docs/business/01-domain-overview.md:52-62`.
- the stock-change read polls because the warehouse cannot notify: `services/fulfillment/src/main/resources/application.yml:47-50`.
- the boundary is a real adapter, not a simulator: `services/fulfillment/src/main/resources/application.yml:28-31`.
