# fulfillment — the e2e contract of element 11 (order processing, pick, pack, parcel, issues, hold)

The 48 requests of the service's own contract suite, every response compared as a **whole document**. Run it through the repo runner, which mints the six tokens and the run's own order hash:

```bash
./run-prove.sh fulfillment      # from eval/ecommerce; runs this scenario twice, back to back
prove validate services/fulfillment/e2e/fulfillment-api.prove.md   # offline, no cluster
```

### What is proven live and what is not

**The deployment has no warehouse.** `InvenTreeWarehouseIntegration` wires its adapter only when
`fulfillment.warehouse.token` is configured, and `.agents/skills/run-apps/manifests/fulfillment/
kustomization.yaml` configures none — so the port has no implementation and the first claim that needs
it answers `500`. That wall is request 9 (`POST /processing/{id}/assignment`) and the run stops there,
as `run-apps` records in its own *Known gaps*. Concretely:

- steps 1–8 are executed and green against the cluster on every run;
- step 9 fails with `500` — `500`, not the `WAREHOUSE_NOT_WIRED` the contract intends, because
  `FulfillmentErrorAdvice` rethrows an error its table does not own (`default -> throw failure`);
- steps 10–48 carry goldens derived from the service's own response documents —
  `ProcessingSnapshot`, `OrdersListEntry`, `IssueDashboardEntry`, `CustomerState`,
  `OrderIntakeController.OrderIntakeView`, `AssignmentController.OrderAssignmentView` and
  `FulfillmentErrorAdvice.Reason`/`Incomplete` — because the wall makes them unobservable here. They
  are the service's declared shapes, not a guess; they become executable the day a warehouse is
  configured.

The scenarios that *can* run green twice in this repo are the healthchecks and the basket contract;
this file reports the wall instead of hiding it.

### Two requests that are not asserted as bodies, and why

- `POST …/assignment` has no request body (the caller is the claimer) and the holder it answers is the
  caller's own JWT subject, which no document can know: it is captured at the granted claim and every
  later golden asserts the captured value, so the identity is still proved to be stable across the
  repeat and the list.
- `GET …/documents/label` (the successful one) is **not carried over**: it answers `application/pdf`
  with a binary body, and prove 0.1.0 has no opaque-body construct — a fence-less response requires a
  zero-byte body and a `text` golden compares bytes (`docs/specs/prove/06-http-step.md` RULE-6), so the
  step could only be asserted as "status 200 + a header", which is exactly the selective assertion this
  conversion forbids. The route's 404 (step 47) is carried. The same omission applies to
  `documents/goods-issue-note` in `docs/specs/fulfillment/prototypes/fulfillment-api.prove.md`; the
  implementation does not render it at all (register D15), so neither file asks for it.

### Why every run can pass (idempotency)

The handover is keyed on its `orderHash` and answers `201` only for an unseen one, so the hash carries
the run's nonce (`sha256:…-{{run_nonce}}`, minted per run by `run-prove.sh`). Each run therefore hands
over *new* orders, its ids are captured, and no golden names an id, a timestamp or a waybill that a
previous run produced. The one assertion the original suite could only make on a virgin database —
`$.items[0]` is the oldest row of an ascending list, so it is never this run's order on a second run —
is made as a subsequence instead: the run's row must be present with exactly these values, wherever the
older rows sit. Step 48 is the only request this conversion adds: the third order's issue is closed at
the end so the next run finds the dashboard it expects (the alternative is a suite that leaves an open
issue behind and fails its own step 37 on the second run).

**vars:**
- base_url: http://127.0.0.1:8081
- shopping_token: override-with---var-shopping_token
- employee_token: override-with---var-employee_token
- other_employee_token: override-with---var-other_employee_token
- resolver_token: override-with---var-resolver_token
- customer_token: override-with---var-customer_token
- run_nonce: override-with---var-run_nonce

## 1. The orders list is closed to an unauthenticated caller

**HTTP request: GET {{base_url}}/orders**

**response:**
Status: 401

## 2. The processing resource is closed to an unauthenticated caller

The path segment is deliberately not a generated id: authentication answers before the resource is
looked up, so the literal only has to be unknown.

**HTTP request: GET {{base_url}}/processing/OP-UNAUTHENTICATED**

**response:**
Status: 401

## 3. Handover from shopping creates one processing — 201

**HTTP request: POST {{base_url}}/orders**
Authorization: Bearer {{shopping_token}}
Content-Type: application/json

```json request
{
  "orderHash": "sha256:1f3c9d0a-{{run_nonce}}",
  "placedAt": "2026-11-19T09:31:12Z",
  "lines": [{ "productNumber": "75423", "name": "LEGO X-Wing 75423", "quantity": 1 }],
  "delivery": { "methodCode": "PARCEL_LOCKER", "location": { "kind": "PICKUP_POINT", "pointId": "KRA01M" } },
  "payment": { "methodCode": "PAY_DEFERRED" },
  "invoicing": { "buyerName": "Jan Kowalski", "nip": null,
                 "address": { "street": "ul. Mineralna 5A", "city": "Kraków", "postalCode": "30-001", "country": "PL" } }
}
```

**response:**
Status: 201

```json response
{
  "processingId": "OP-2026-0001",
  "state": "pending"
}
```

**capture processingId:** $.processingId
**ignore:**
- $.processingId

## 4. The same order again is the same processing — 200, nothing created

**HTTP request: POST {{base_url}}/orders**
Authorization: Bearer {{shopping_token}}
Content-Type: application/json

```json request
{
  "orderHash": "sha256:1f3c9d0a-{{run_nonce}}",
  "placedAt": "2026-11-19T09:31:12Z",
  "lines": [{ "productNumber": "75423", "name": "LEGO X-Wing 75423", "quantity": 1 }],
  "delivery": { "methodCode": "PARCEL_LOCKER", "location": { "kind": "PICKUP_POINT", "pointId": "KRA01M" } },
  "payment": { "methodCode": "PAY_DEFERRED" },
  "invoicing": { "buyerName": "Jan Kowalski", "nip": null,
                 "address": { "street": "ul. Mineralna 5A", "city": "Kraków", "postalCode": "30-001", "country": "PL" } }
}
```

**response:**
Status: 200

```json response
{
  "processingId": "{{processingId}}",
  "state": "pending",
  "duplicate": true
}
```

## 5. The same hash over a different order is a contract error — 409

**HTTP request: POST {{base_url}}/orders**
Authorization: Bearer {{shopping_token}}
Content-Type: application/json

```json request
{
  "orderHash": "sha256:1f3c9d0a-{{run_nonce}}",
  "placedAt": "2026-11-19T09:31:12Z",
  "lines": [{ "productNumber": "75423", "name": "LEGO X-Wing 75423", "quantity": 2 }],
  "delivery": { "methodCode": "PARCEL_LOCKER", "location": { "kind": "PICKUP_POINT", "pointId": "KRA01M" } },
  "payment": { "methodCode": "PAY_DEFERRED" },
  "invoicing": { "buyerName": "Jan Kowalski", "nip": null,
                 "address": { "street": "ul. Mineralna 5A", "city": "Kraków", "postalCode": "30-001", "country": "PL" } }
}
```

**response:**
Status: 409

```json response
{
  "error": "ORDER_HASH_CONFLICT"
}
```

## 6. An incomplete order is refused with every component it did not carry — 422

**HTTP request: POST {{base_url}}/orders**
Authorization: Bearer {{shopping_token}}
Content-Type: application/json

```json request
{ "orderHash": "sha256:bad-{{run_nonce}}", "placedAt": "2026-11-19T09:31:12Z", "lines": [] }
```

**response:**
Status: 422

```json response
{
  "error": "ORDER_INCOMPLETE",
  "missing": [
    "lines",
    "delivery",
    "payment",
    "invoicing"
  ]
}
```

## 7. A pickup point without its id is refused, and the payload names the part — 422

**HTTP request: POST {{base_url}}/orders**
Authorization: Bearer {{shopping_token}}
Content-Type: application/json

```json request
{
  "orderHash": "sha256:no-point-{{run_nonce}}",
  "placedAt": "2026-11-19T09:31:12Z",
  "lines": [{ "productNumber": "75423", "name": "LEGO X-Wing 75423", "quantity": 1 }],
  "delivery": { "methodCode": "PARCEL_LOCKER", "location": { "kind": "PICKUP_POINT", "pointId": null } },
  "payment": { "methodCode": "PAY_DEFERRED" },
  "invoicing": { "buyerName": "Jan Kowalski", "nip": null,
                 "address": { "street": "ul. Mineralna 5A", "city": "Kraków", "postalCode": "30-001", "country": "PL" } }
}
```

**response:**
Status: 422

```json response
{
  "error": "ORDER_INCOMPLETE",
  "missing": [
    "delivery.location.pointId"
  ]
}
```

## 8. The orders list carries the new order — pending, unclaimed, nothing packed

The list is ordered by placement and every run's orders share the fixture's placement time, so the row
is asserted as a subsequence: present with exactly these values, wherever the older rows sit.

**HTTP request: GET {{base_url}}/orders**
Authorization: Bearer {{employee_token}}

**response:**
Status: 200

```json response
{
  "items": [
    {
      "processingId": "{{processingId}}",
      "state": "pending",
      "assignee": null,
      "recipient": "Jan Kowalski",
      "positionProgress": "0/1 packed",
      "placedAt": "2026-11-19T09:31:12Z",
      "onHold": false
    }
  ]
}
```

**ignore others:**
- $.items

## 9. An employee claims the order — 201, and the holder is the caller

The holder is the caller's own JWT subject: captured here, never written down, and asserted from the
next step on. This is the request the deployment answers `500` instead — see the header.

**HTTP request: POST {{base_url}}/processing/{{processingId}}/assignment**
Authorization: Bearer {{employee_token}}

**response:**
Status: 201

```json response
{
  "processingId": "{{processingId}}",
  "state": "assigned",
  "assignee": "the-caller"
}
```

**capture assignee:** $.assignee
**ignore:**
- $.assignee

## 10. A second employee is refused, never queued — 409

**HTTP request: POST {{base_url}}/processing/{{processingId}}/assignment**
Authorization: Bearer {{other_employee_token}}

**response:**
Status: 409

```json response
{
  "error": "ALREADY_ASSIGNED"
}
```

## 11. The same employee again is a no-op — 200, no second claim

**HTTP request: POST {{base_url}}/processing/{{processingId}}/assignment**
Authorization: Bearer {{employee_token}}

**response:**
Status: 200

```json response
{
  "processingId": "{{processingId}}",
  "state": "assigned",
  "assignee": "{{assignee}}"
}
```

## 12. The list followed the claim

**HTTP request: GET {{base_url}}/orders**
Authorization: Bearer {{employee_token}}

**response:**
Status: 200

```json response
{
  "items": [
    {
      "processingId": "{{processingId}}",
      "state": "assigned",
      "assignee": "{{assignee}}",
      "recipient": "Jan Kowalski",
      "positionProgress": "0/1 packed",
      "placedAt": "2026-11-19T09:31:12Z",
      "onHold": false
    }
  ]
}
```

**ignore others:**
- $.items

## 13. The handover is closed to every scope but the shopping service — 403

**HTTP request: POST {{base_url}}/orders**
Authorization: Bearer {{employee_token}}
Content-Type: application/json

```json request
{ "orderHash": "sha256:not-mine-{{run_nonce}}", "placedAt": "2026-11-19T09:31:12Z", "lines": [] }
```

**response:**
Status: 403

## 14. The processing snapshot — one document, every screen

**HTTP request: GET {{base_url}}/processing/{{processingId}}**
Authorization: Bearer {{employee_token}}

**response:**
Status: 200

```json response
{
  "processingId": "{{processingId}}",
  "state": "assigned",
  "assignee": "{{assignee}}",
  "positions": [
    {
      "productNumber": "75423",
      "quantity": 1,
      "state": "awaitingScan"
    }
  ],
  "parcel": null,
  "issue": null,
  "openIssues": 0
}
```

## 15. The resolver scope opens the same read-only state

**HTTP request: GET {{base_url}}/processing/{{processingId}}**
Authorization: Bearer {{resolver_token}}

**response:**
Status: 200

```json response
{
  "processingId": "{{processingId}}",
  "state": "assigned",
  "assignee": "{{assignee}}",
  "positions": [
    {
      "productNumber": "75423",
      "quantity": 1,
      "state": "awaitingScan"
    }
  ],
  "parcel": null,
  "issue": null,
  "openIssues": 0
}
```

## 16. The pick list — one line, and the walk the warehouse answers

`generatedAt` is the instant of the read and the stops are the warehouse's own document, so both are
excluded from the comparison and the stops are declared unchecked (an empty golden array, the
grammar's explicit way to say so) — the alternative, inventing a shelf, would assert a warehouse that
does not exist in this eval.

**HTTP request: GET {{base_url}}/processing/{{processingId}}/pick-list**
Authorization: Bearer {{employee_token}}

**response:**
Status: 200

```json response
{
  "processingId": "{{processingId}}",
  "generatedAt": "2026-11-19T09:31:12Z",
  "lines": [
    {
      "productNumber": "75423",
      "name": "LEGO X-Wing 75423",
      "quantity": 1,
      "state": "awaitingScan",
      "locations": []
    }
  ],
  "shortfalls": []
}
```

**ignore:**
- $.generatedAt
**ignore others:**
- $.lines[0].locations

## 17. The first scan is `picked`, and it registers the parcel

**HTTP request: POST {{base_url}}/processing/{{processingId}}/positions/75423**
Authorization: Bearer {{employee_token}}
Content-Type: application/json

```json request
{ "confirmation": "picked" }
```

**response:**
Status: 200

```json response
{
  "processingId": "{{processingId}}",
  "state": "picking",
  "assignee": "{{assignee}}",
  "positions": [
    {
      "productNumber": "75423",
      "quantity": 1,
      "state": "picked"
    }
  ],
  "parcel": {
    "reference": "parcel-reference",
    "waybill": "carrier-waybill",
    "legState": "parcelRegistered"
  },
  "issue": null,
  "openIssues": 0
}
```

**capture parcel_reference:** $.parcel.reference
**capture parcel_waybill:** $.parcel.waybill
**ignore:**
- $.parcel.reference
- $.parcel.waybill
- $.parcel.legState

## 18. The same scan again is a no-op — the parcel identity is unchanged

**HTTP request: POST {{base_url}}/processing/{{processingId}}/positions/75423**
Authorization: Bearer {{employee_token}}
Content-Type: application/json

```json request
{ "confirmation": "picked" }
```

**response:**
Status: 200

```json response
{
  "processingId": "{{processingId}}",
  "state": "picking",
  "assignee": "{{assignee}}",
  "positions": [
    {
      "productNumber": "75423",
      "quantity": 1,
      "state": "picked"
    }
  ],
  "parcel": {
    "reference": "{{parcel_reference}}",
    "waybill": "{{parcel_waybill}}",
    "legState": "parcelRegistered"
  },
  "issue": null,
  "openIssues": 0
}
```

**ignore:**
- $.parcel.legState

## 19. A position the order does not have — 404

**HTTP request: POST {{base_url}}/processing/{{processingId}}/positions/40404**
Authorization: Bearer {{employee_token}}
Content-Type: application/json

```json request
{ "confirmation": "picked" }
```

**response:**
Status: 404

```json response
{
  "error": "POSITION_NOT_FOUND"
}
```

## 20. Packing is the separate second step — `packed`, and the order is packed

**HTTP request: POST {{base_url}}/processing/{{processingId}}/packing**
Authorization: Bearer {{employee_token}}
Content-Type: application/json

```json request
{ "productNumbers": ["75423"] }
```

**response:**
Status: 200

```json response
{
  "processingId": "{{processingId}}",
  "state": "packed",
  "assignee": "{{assignee}}",
  "positions": [
    {
      "productNumber": "75423",
      "quantity": 1,
      "state": "packed"
    }
  ],
  "parcel": {
    "reference": "{{parcel_reference}}",
    "waybill": "{{parcel_waybill}}",
    "legState": "parcelRegistered"
  },
  "issue": null,
  "openIssues": 0
}
```

**ignore:**
- $.parcel.legState

## 21. Ready for delivery — the decision grants and names the waybill

**HTTP request: POST {{base_url}}/processing/{{processingId}}/readiness**
Authorization: Bearer {{employee_token}}

**response:**
Status: 200

```json response
{
  "processingId": "{{processingId}}",
  "state": "readyForDelivery",
  "assignee": "{{assignee}}",
  "positions": [
    {
      "productNumber": "75423",
      "quantity": 1,
      "state": "packed"
    }
  ],
  "parcel": {
    "reference": "{{parcel_reference}}",
    "waybill": "{{parcel_waybill}}",
    "legState": "parcelRegistered"
  },
  "issue": null,
  "openIssues": 0
}
```

**ignore:**
- $.parcel.legState

## 22. The list followed the whole progression

**HTTP request: GET {{base_url}}/orders**
Authorization: Bearer {{employee_token}}

**response:**
Status: 200

```json response
{
  "items": [
    {
      "processingId": "{{processingId}}",
      "state": "readyForDelivery",
      "assignee": "{{assignee}}",
      "recipient": "Jan Kowalski",
      "positionProgress": "1/1 packed",
      "placedAt": "2026-11-19T09:31:12Z",
      "onHold": false
    }
  ]
}
```

**ignore others:**
- $.items

## 23. A second order — two lines, handed over for the readiness refusal

**HTTP request: POST {{base_url}}/orders**
Authorization: Bearer {{shopping_token}}
Content-Type: application/json

```json request
{
  "orderHash": "sha256:2b7e4c11-{{run_nonce}}",
  "placedAt": "2026-11-19T10:02:00Z",
  "lines": [{ "productNumber": "75423", "name": "LEGO X-Wing 75423", "quantity": 1 },
            { "productNumber": "99881", "name": "LEGO Orchidea 99881", "quantity": 3 }],
  "delivery": { "methodCode": "PARCEL_LOCKER", "location": { "kind": "PICKUP_POINT", "pointId": "KRA01M" } },
  "payment": { "methodCode": "PAY_DEFERRED" },
  "invoicing": { "buyerName": "Jan Kowalski", "nip": null,
                 "address": { "street": "ul. Mineralna 5A", "city": "Kraków", "postalCode": "30-001", "country": "PL" } }
}
```

**response:**
Status: 201

```json response
{
  "processingId": "OP-2026-0002",
  "state": "pending"
}
```

**capture openProcessingId:** $.processingId
**ignore:**
- $.processingId

## 24. The second order is claimed

**HTTP request: POST {{base_url}}/processing/{{openProcessingId}}/assignment**
Authorization: Bearer {{employee_token}}

**response:**
Status: 201

```json response
{
  "processingId": "{{openProcessingId}}",
  "state": "assigned",
  "assignee": "{{assignee}}"
}
```

## 25. One of its two positions is scanned — the order is `picking`

**HTTP request: POST {{base_url}}/processing/{{openProcessingId}}/positions/75423**
Authorization: Bearer {{employee_token}}
Content-Type: application/json

```json request
{ "confirmation": "picked" }
```

**response:**
Status: 200

```json response
{
  "processingId": "{{openProcessingId}}",
  "state": "picking",
  "assignee": "{{assignee}}",
  "positions": [
    {
      "productNumber": "75423",
      "quantity": 1,
      "state": "picked"
    },
    {
      "productNumber": "99881",
      "quantity": 3,
      "state": "awaitingScan"
    }
  ],
  "parcel": {
    "reference": "parcel-reference",
    "waybill": "carrier-waybill",
    "legState": "parcelRegistered"
  },
  "issue": null,
  "openIssues": 0
}
```

**ignore:**
- $.parcel.reference
- $.parcel.waybill
- $.parcel.legState

## 26. Packing what is picked leaves the order `picking` — one position is still open

**HTTP request: POST {{base_url}}/processing/{{openProcessingId}}/packing**
Authorization: Bearer {{employee_token}}
Content-Type: application/json

```json request
{ "productNumbers": ["75423"] }
```

**response:**
Status: 200

```json response
{
  "processingId": "{{openProcessingId}}",
  "state": "picking",
  "assignee": "{{assignee}}",
  "positions": [
    {
      "productNumber": "75423",
      "quantity": 1,
      "state": "packed"
    },
    {
      "productNumber": "99881",
      "quantity": 3,
      "state": "awaitingScan"
    }
  ],
  "parcel": {
    "reference": "parcel-reference",
    "waybill": "carrier-waybill",
    "legState": "parcelRegistered"
  },
  "issue": null,
  "openIssues": 0
}
```

**ignore:**
- $.parcel.reference
- $.parcel.waybill
- $.parcel.legState

## 27. Readiness is refused while a position is open — 409 with the decision's reason

**HTTP request: POST {{base_url}}/processing/{{openProcessingId}}/readiness**
Authorization: Bearer {{employee_token}}

**response:**
Status: 409

```json response
{
  "error": "NOT_READY",
  "reasons": [
    "notPacked"
  ]
}
```

## 28. One issue holds the whole order — 201, and the order is `onHold`

The reported-at instant is the service's clock: captured here, excluded from this comparison, and
asserted from the next document on.

**HTTP request: POST {{base_url}}/processing/{{openProcessingId}}/issues**
Authorization: Bearer {{employee_token}}
Content-Type: application/json

```json request
{ "kind": "LOST", "productNumber": "99881" }
```

**response:**
Status: 201

```json response
{
  "processingId": "{{openProcessingId}}",
  "state": "onHold",
  "assignee": "{{assignee}}",
  "positions": [
    {
      "productNumber": "75423",
      "quantity": 1,
      "state": "packed"
    },
    {
      "productNumber": "99881",
      "quantity": 3,
      "state": "awaitingScan"
    }
  ],
  "parcel": {
    "reference": "parcel-reference",
    "waybill": "carrier-waybill",
    "legState": "parcelRegistered"
  },
  "issue": {
    "issueId": "ISS-2026-0001",
    "kind": "LOST",
    "productNumber": "99881",
    "reportedBy": "{{assignee}}",
    "reportedAt": "2026-11-19T09:31:12Z",
    "closedAt": null
  },
  "openIssues": 1,
  "issueId": "ISS-2026-0001",
  "orderState": "onHold"
}
```

**capture issueId:** $.issueId
**capture issue_reported_at:** $.issue.reportedAt
**ignore:**
- $.issue.issueId
- $.issueId
- $.issue.reportedAt
- $.parcel.reference
- $.parcel.waybill
- $.parcel.legState

## 29. A second issue on a held order is recorded, and places no second hold

**HTTP request: POST {{base_url}}/processing/{{openProcessingId}}/issues**
Authorization: Bearer {{employee_token}}
Content-Type: application/json

```json request
{ "kind": "WRONG_LOCATION", "productNumber": "99881" }
```

**response:**
Status: 201

```json response
{
  "processingId": "{{openProcessingId}}",
  "state": "onHold",
  "assignee": "{{assignee}}",
  "positions": [
    {
      "productNumber": "75423",
      "quantity": 1,
      "state": "packed"
    },
    {
      "productNumber": "99881",
      "quantity": 3,
      "state": "awaitingScan"
    }
  ],
  "parcel": {
    "reference": "parcel-reference",
    "waybill": "carrier-waybill",
    "legState": "parcelRegistered"
  },
  "issue": {
    "issueId": "{{issueId}}",
    "kind": "LOST",
    "productNumber": "99881",
    "reportedBy": "{{assignee}}",
    "reportedAt": "{{issue_reported_at}}",
    "closedAt": null
  },
  "openIssues": 2,
  "issueId": "ISS-2026-0002",
  "orderState": "onHold"
}
```

**capture secondIssueId:** $.issueId
**ignore:**
- $.issueId
- $.parcel.reference
- $.parcel.waybill
- $.parcel.legState

## 30. A hold blocks every command of the order, the scan of an open position included

**HTTP request: POST {{base_url}}/processing/{{openProcessingId}}/positions/99881**
Authorization: Bearer {{employee_token}}
Content-Type: application/json

```json request
{ "confirmation": "picked" }
```

**response:**
Status: 409

```json response
{
  "error": "ON_HOLD"
}
```

## 31. Readiness too, and the decision names the hold

**HTTP request: POST {{base_url}}/processing/{{openProcessingId}}/readiness**
Authorization: Bearer {{employee_token}}

**response:**
Status: 409

```json response
{
  "error": "NOT_READY",
  "reasons": [
    "onHold"
  ]
}
```

## 32. The resolver's dashboard carries the open gaps

`ageSeconds` is the age of the row at the instant the list is served, so it is excluded; every other
field is asserted, and the two rows are matched in order with any older rows around them ignored.

**HTTP request: GET {{base_url}}/issues**
Authorization: Bearer {{resolver_token}}

**response:**
Status: 200

```json response
{
  "items": [
    {
      "processingId": "{{openProcessingId}}",
      "orderState": "onHold",
      "assignee": "{{assignee}}",
      "issueId": "{{issueId}}",
      "kind": "LOST",
      "product": {
        "productNumber": "99881",
        "name": "LEGO Orchidea 99881"
      },
      "reportedBy": "{{assignee}}",
      "reportedAt": "{{issue_reported_at}}",
      "ageSeconds": 0
    },
    {
      "processingId": "{{openProcessingId}}",
      "orderState": "onHold",
      "assignee": "{{assignee}}",
      "issueId": "{{secondIssueId}}",
      "kind": "WRONG_LOCATION",
      "product": {
        "productNumber": "99881",
        "name": "LEGO Orchidea 99881"
      },
      "reportedBy": "{{assignee}}",
      "reportedAt": "{{issue_reported_at}}",
      "ageSeconds": 0
    }
  ]
}
```

**ignore:**
- $.items[*].ageSeconds
**ignore others:**
- $.items

## 33. The resolver endpoints are closed to the employee scope — 403

**HTTP request: GET {{base_url}}/issues**
Authorization: Bearer {{employee_token}}

**response:**
Status: 403

## 34. A resume that leaves an issue open is refused, and says how many remain

**HTTP request: POST {{base_url}}/processing/{{openProcessingId}}/hold/resume**
Authorization: Bearer {{resolver_token}}
Content-Type: application/json

```json request
{ "closedIssueIds": ["{{issueId}}"] }
```

**response:**
Status: 409

```json response
{
  "error": "ISSUES_REMAIN",
  "openIssues": 1
}
```

## 35. An issue the order does not account for is the unknown resource it is — 404

**HTTP request: POST {{base_url}}/processing/{{openProcessingId}}/hold/resume**
Authorization: Bearer {{resolver_token}}
Content-Type: application/json

```json request
{ "closedIssueIds": ["ISS-2026-9999"] }
```

**response:**
Status: 404

```json response
{
  "error": "ISSUE_UNKNOWN"
}
```

## 36. The resume that names every open issue lifts the hold to the state it was held from

The parcel's legs are the carrier's: the two parcel identities are the captured ones, the leg state is
excluded because it is the carrier's own progression (element 03 RULE-4).

**HTTP request: POST {{base_url}}/processing/{{openProcessingId}}/hold/resume**
Authorization: Bearer {{resolver_token}}
Content-Type: application/json

```json request
{ "closedIssueIds": ["{{issueId}}", "{{secondIssueId}}"] }
```

**response:**
Status: 200

```json response
{
  "processingId": "{{openProcessingId}}",
  "state": "picking",
  "assignee": "{{assignee}}",
  "positions": [
    {
      "productNumber": "75423",
      "quantity": 1,
      "state": "packed"
    },
    {
      "productNumber": "99881",
      "quantity": 3,
      "state": "awaitingScan"
    }
  ],
  "parcel": {
    "reference": "parcel-reference",
    "waybill": "carrier-waybill",
    "legState": "parcelRegistered"
  },
  "issue": null,
  "openIssues": 0,
  "closedIssueIds": [
    "{{issueId}}",
    "{{secondIssueId}}"
  ]
}
```

**ignore:**
- $.parcel.reference
- $.parcel.waybill
- $.parcel.legState

## 37. The dashboard drops the order whose hold was lifted

**HTTP request: GET {{base_url}}/issues**
Authorization: Bearer {{resolver_token}}

**response:**
Status: 200

```json response
{
  "items": []
}
```

## 38. A resume of an order that is not held is the no-op — especially for the employee scope

**HTTP request: POST {{base_url}}/processing/{{openProcessingId}}/hold/resume**
Authorization: Bearer {{employee_token}}
Content-Type: application/json

```json request
{ "closedIssueIds": [] }
```

**response:**
Status: 200

```json response
{
  "processingId": "{{openProcessingId}}",
  "state": "picking",
  "assignee": "{{assignee}}",
  "positions": [
    {
      "productNumber": "75423",
      "quantity": 1,
      "state": "packed"
    },
    {
      "productNumber": "99881",
      "quantity": 3,
      "state": "awaitingScan"
    }
  ],
  "parcel": {
    "reference": "parcel-reference",
    "waybill": "carrier-waybill",
    "legState": "parcelRegistered"
  },
  "issue": null,
  "openIssues": 0,
  "closedIssueIds": []
}
```

**ignore:**
- $.parcel.reference
- $.parcel.waybill
- $.parcel.legState

## 39. A third order, held for a gap nobody closed yet

**HTTP request: POST {{base_url}}/orders**
Authorization: Bearer {{shopping_token}}
Content-Type: application/json

```json request
{
  "orderHash": "sha256:3c9d7e21-{{run_nonce}}",
  "placedAt": "2026-11-19T10:41:09Z",
  "lines": [{ "productNumber": "75423", "name": "LEGO X-Wing 75423", "quantity": 1 }],
  "delivery": { "methodCode": "PARCEL_LOCKER", "location": { "kind": "PICKUP_POINT", "pointId": "KRA01M" } },
  "payment": { "methodCode": "PAY_DEFERRED" },
  "invoicing": { "buyerName": "Jan Kowalski", "nip": null,
                 "address": { "street": "ul. Mineralna 5A", "city": "Kraków", "postalCode": "30-001", "country": "PL" } }
}
```

**response:**
Status: 201

```json response
{
  "processingId": "OP-2026-0003",
  "state": "pending"
}
```

**capture heldProcessingId:** $.processingId
**ignore:**
- $.processingId

## 40. The third order is claimed

**HTTP request: POST {{base_url}}/processing/{{heldProcessingId}}/assignment**
Authorization: Bearer {{employee_token}}

**response:**
Status: 201

```json response
{
  "processingId": "{{heldProcessingId}}",
  "state": "assigned",
  "assignee": "{{assignee}}"
}
```

## 41. Its only position is scanned — the order is `picking`

**HTTP request: POST {{base_url}}/processing/{{heldProcessingId}}/positions/75423**
Authorization: Bearer {{employee_token}}
Content-Type: application/json

```json request
{ "confirmation": "picked" }
```

**response:**
Status: 200

```json response
{
  "processingId": "{{heldProcessingId}}",
  "state": "picking",
  "assignee": "{{assignee}}",
  "positions": [
    {
      "productNumber": "75423",
      "quantity": 1,
      "state": "picked"
    }
  ],
  "parcel": {
    "reference": "parcel-reference",
    "waybill": "carrier-waybill",
    "legState": "parcelRegistered"
  },
  "issue": null,
  "openIssues": 0
}
```

**ignore:**
- $.parcel.reference
- $.parcel.waybill
- $.parcel.legState

## 42. A stolen position holds the order — 201

**HTTP request: POST {{base_url}}/processing/{{heldProcessingId}}/issues**
Authorization: Bearer {{employee_token}}
Content-Type: application/json

```json request
{ "kind": "STOLEN", "productNumber": "75423" }
```

**response:**
Status: 201

```json response
{
  "processingId": "{{heldProcessingId}}",
  "state": "onHold",
  "assignee": "{{assignee}}",
  "positions": [
    {
      "productNumber": "75423",
      "quantity": 1,
      "state": "picked"
    }
  ],
  "parcel": {
    "reference": "parcel-reference",
    "waybill": "carrier-waybill",
    "legState": "parcelRegistered"
  },
  "issue": {
    "issueId": "ISS-2026-0003",
    "kind": "STOLEN",
    "productNumber": "75423",
    "reportedBy": "{{assignee}}",
    "reportedAt": "2026-11-19T09:31:12Z",
    "closedAt": null
  },
  "openIssues": 1,
  "issueId": "ISS-2026-0003",
  "orderState": "onHold"
}
```

**capture heldIssueId:** $.issueId
**ignore:**
- $.issue.issueId
- $.issueId
- $.issue.reportedAt
- $.parcel.reference
- $.parcel.waybill
- $.parcel.legState

## 43. An empty request cannot vouch for the gap — 409

**HTTP request: POST {{base_url}}/processing/{{heldProcessingId}}/hold/resume**
Authorization: Bearer {{employee_token}}
Content-Type: application/json

```json request
{ "closedIssueIds": [] }
```

**response:**
Status: 409

```json response
{
  "error": "ISSUES_REMAIN",
  "openIssues": 1
}
```

## 44. The customer's state view — the state, the order and the delivery

No employee, no issue and no amount is a column of this document (element 18). The legs are the
carrier's: the registration leg must be there, its instant is the service's clock (excluded), and any
later leg the carrier reported is allowed.

**HTTP request: GET {{base_url}}/processing/{{processingId}}/state**
Authorization: Bearer {{customer_token}}

**response:**
Status: 200

```json response
{
  "state": "readyForDelivery",
  "lines": [
    {
      "productNumber": "75423",
      "name": "LEGO X-Wing 75423",
      "quantity": 1
    }
  ],
  "delivery": {
    "methodCode": "PARCEL_LOCKER",
    "location": {
      "kind": "PICKUP_POINT",
      "pointId": "KRA01M",
      "address": null
    }
  },
  "legs": [
    {
      "leg": "L1",
      "at": "2026-11-19T09:31:12Z"
    }
  ]
}
```

**ignore:**
- $.legs[*].at
**ignore others:**
- $.legs

## 45. An unknown processing on a command — 404

**HTTP request: POST {{base_url}}/processing/OP-DOES-NOT-EXIST/assignment**
Authorization: Bearer {{employee_token}}

**response:**
Status: 404

```json response
{
  "error": "PROCESSING_NOT_FOUND"
}
```

## 46. An unknown processing on the read — 404

**HTTP request: GET {{base_url}}/processing/OP-DOES-NOT-EXIST**
Authorization: Bearer {{employee_token}}

**response:**
Status: 404

```json response
{
  "error": "PROCESSING_NOT_FOUND"
}
```

## 47. The same refusal on the documents route — one 404 code per /processing/{id}/… path

**HTTP request: GET {{base_url}}/processing/OP-DOES-NOT-EXIST/documents/label**
Authorization: Bearer {{employee_token}}

**response:**
Status: 404

```json response
{
  "error": "PROCESSING_NOT_FOUND"
}
```

## 48. The third order's issue is closed, so the next run finds the dashboard it expects

This request is the one addition of this conversion: the suite ends holding an order, and an open issue
left behind would make the *second* run see it in step 32's list and fail step 37's empty dashboard.
Closing it is the deterministic reset that lets the scenario pass twice.

**HTTP request: POST {{base_url}}/processing/{{heldProcessingId}}/hold/resume**
Authorization: Bearer {{employee_token}}
Content-Type: application/json

```json request
{ "closedIssueIds": ["{{heldIssueId}}"] }
```

**response:**
Status: 200

```json response
{
  "processingId": "{{heldProcessingId}}",
  "state": "picking",
  "assignee": "{{assignee}}",
  "positions": [
    {
      "productNumber": "75423",
      "quantity": 1,
      "state": "picked"
    }
  ],
  "parcel": {
    "reference": "parcel-reference",
    "waybill": "carrier-waybill",
    "legState": "parcelRegistered"
  },
  "issue": null,
  "openIssues": 0,
  "closedIssueIds": [
    "{{heldIssueId}}"
  ]
}
```

**ignore:**
- $.parcel.reference
- $.parcel.waybill
- $.parcel.legState
