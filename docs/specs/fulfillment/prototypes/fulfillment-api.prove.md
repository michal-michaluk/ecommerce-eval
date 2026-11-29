# Fulfillment HTTP API — the element-11 contract (the prototypes document)

The requests of the element-11 prototype contract, every response compared as a **whole document**. This is the contract as the specs state it; the service's own suite
is `services/fulfillment/e2e/fulfillment-api.prove.md`, which carries the same routes plus the paths
phase 1 added. Run this one through the repo runner:

```bash
./run-prove.sh fulfillment      # from eval/ecommerce; runs this scenario twice, back to back
prove validate docs/specs/fulfillment/prototypes/fulfillment-api.prove.md   # offline, no cluster
```

### The identifiers the original expected to already exist

The prototype named `OP-2026-0001`, `OP-2026-0002`, `OP-2026-0003` and `ISS-2026-0031` as fixtures —
values nothing in the file created, and ids a sequence mints per deployment. Every one of them is now
**created by the scenario and captured**: the first order is handed over in step 3, the second in step
14 (the order the readiness refusal and the hold need), the third in step 22 (the order held for a gap
nobody closes), and each issue is captured from the answer that wrote it. No id, instant or waybill is
written into a golden.

### The one thing this deployment cannot do

`POST /processing/{id}/assignment` needs the warehouse adapter, and this cluster configures none
(`.agents/skills/run-apps` *Known gaps*): the route answers `500` on every run. Step 7 is therefore the
wall for this file, exactly as it is for the service's own suite; steps after it carry goldens derived
from the service's response documents (`ProcessingSnapshot`, `PickList`, `OrdersListEntry`,
`IssueDashboardEntry`, `CustomerState`, `FulfillmentErrorAdvice`) and become executable the day a
warehouse is configured.

### Not carried over: the two document routes

`GET …/documents/goods-issue-note` and `GET …/documents/label` answer `application/pdf` with a binary
body. prove 0.1.0 has no opaque-body construct (`docs/specs/prove/06-http-step.md` RULE-6: a fence-less
response requires a zero-byte body, a `text` golden compares bytes), so they could only be asserted as
"status 200 plus a header" — the selective assertion this conversion forbids. The goods-issue note is
not implemented at all (register D15), so the service's own suite does not ask for it either.

### Why the scenario can pass twice

The handover is keyed on its `orderHash` and answers `201` only for a hash it has never seen, so every
hash carries the run's nonce minted by `run-prove.sh`; each run hands over new orders, its ids are
captured, and step 28 closes the last open issue so the next run starts from the dashboard it expects.

**vars:**
- base_url: http://127.0.0.1:8081
- shopping_token: override-with---var-shopping_token
- employee_token: override-with---var-employee_token
- other_employee_token: override-with---var-other_employee_token
- resolver_token: override-with---var-resolver_token
- customer_token: override-with---var-customer_token
- run_nonce: override-with---var-run_nonce

## 1. Unauthenticated — the orders list

**HTTP request: GET {{base_url}}/orders**

**response:**
Status: 401

## 2. Unauthenticated — the processing resource

The path segment is not a generated id on purpose: authentication answers before the resource is
looked up.

**HTTP request: GET {{base_url}}/processing/OP-UNAUTHENTICATED**

**response:**
Status: 401

## 3. Handover from shopping (element 12)

**HTTP request: POST {{base_url}}/orders**
Authorization: Bearer {{shopping_token}}
Content-Type: application/json

```json request
{
  "orderHash": "sha256:proto-1f3c9d0a-{{run_nonce}}",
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

## 4. The same order again — idempotent, no second processing

**HTTP request: POST {{base_url}}/orders**
Authorization: Bearer {{shopping_token}}
Content-Type: application/json

```json request
{
  "orderHash": "sha256:proto-1f3c9d0a-{{run_nonce}}",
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

## 5. Incomplete order — rejected, no processing record (element 01 RULE-3)

**HTTP request: POST {{base_url}}/orders**
Authorization: Bearer {{shopping_token}}
Content-Type: application/json

```json request
{ "orderHash": "sha256:proto-bad-{{run_nonce}}", "placedAt": "2026-11-19T09:31:12Z", "lines": [] }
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

## 6. Orders list (element 15)

The list is ordered by placement and the fixture's placements share one instant, so the run's row is
asserted as a subsequence: present with these values, wherever the older rows sit.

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

## 7. Assignment (elements 07, 15) — the holder is the caller, captured never written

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

## 8. A second employee — refused, never queued

**HTTP request: POST {{base_url}}/processing/{{processingId}}/assignment**
Authorization: Bearer {{other_employee_token}}

**response:**
Status: 409

```json response
{
  "error": "ALREADY_ASSIGNED"
}
```

## 9. Pick list (element 10)

`generatedAt` is the instant of the read and the stops are the warehouse's own document: both are
excluded, and the stops are declared unchecked in the grammar's explicit way (an empty golden array) —
inventing a shelf would assert a warehouse this eval never runs.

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

## 10. One scan is `picked` (elements 02, 16)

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

## 11. The same scan again is idempotent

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

## 12. Packing is the separate second step (element 02 `pack`, element 16)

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

## 13. Ready for delivery (element 08) — the waybill is the carrier's, captured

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

## 14. A second order, for the refusal and the hold — the fixture the original assumed

**HTTP request: POST {{base_url}}/orders**
Authorization: Bearer {{shopping_token}}
Content-Type: application/json

```json request
{
  "orderHash": "sha256:proto-2b7e4c11-{{run_nonce}}",
  "placedAt": "2026-11-19T10:02:00Z",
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
  "processingId": "OP-2026-0002",
  "state": "pending"
}
```

**capture openProcessingId:** $.processingId
**ignore:**
- $.processingId

## 15. The second order is claimed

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

## 16. Its position is scanned — the parcel exists, the order is `picking`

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

## 17. Not ready — a position of the order is still open (element 08)

The decision table evaluates the parcel first (DT-08-7), the hold second (DT-08-4) and the packed
state third (DT-08-3): an assigned order with a registered parcel that is not packed is refused with
`notPacked`, and that is the one reason it names.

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

## 18. Issues and hold (elements 04, 09, 17) — one issue holds the whole order

**HTTP request: POST {{base_url}}/processing/{{openProcessingId}}/issues**
Authorization: Bearer {{employee_token}}
Content-Type: application/json

```json request
{ "kind": "LOST", "productNumber": "75423" }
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
      "state": "picked"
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
    "productNumber": "75423",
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

## 19. The resolver's dashboard carries the open gap (element 17)

The age of a row is read at the instant the list is served, so it is excluded; the row itself is
asserted in full and matched as a subsequence so older open rows can sit around it.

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
        "productNumber": "75423",
        "name": "LEGO X-Wing 75423"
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

## 20. The resolver endpoints are closed to the employee scope

**HTTP request: GET {{base_url}}/issues**
Authorization: Bearer {{employee_token}}

**response:**
Status: 403

## 21. Resume from hold (element 09 H5/H6) — the state it was held from, and the issues closed

**HTTP request: POST {{base_url}}/processing/{{openProcessingId}}/hold/resume**
Authorization: Bearer {{resolver_token}}
Content-Type: application/json

```json request
{ "closedIssueIds": ["{{issueId}}"] }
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
    "{{issueId}}"
  ]
}
```

**ignore:**
- $.parcel.reference
- $.parcel.waybill
- $.parcel.legState

## 22. A third order, held for a gap nobody closed — the fixture the original assumed

**HTTP request: POST {{base_url}}/orders**
Authorization: Bearer {{shopping_token}}
Content-Type: application/json

```json request
{
  "orderHash": "sha256:proto-3c9d7e21-{{run_nonce}}",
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

**capture thirdProcessingId:** $.processingId
**ignore:**
- $.processingId

## 23. The third order is claimed, so the issue has an assignee to name

**HTTP request: POST {{base_url}}/processing/{{thirdProcessingId}}/assignment**
Authorization: Bearer {{employee_token}}

**response:**
Status: 201

```json response
{
  "processingId": "{{thirdProcessingId}}",
  "state": "assigned",
  "assignee": "{{assignee}}"
}
```

## 24. Its issue holds the order

**HTTP request: POST {{base_url}}/processing/{{thirdProcessingId}}/issues**
Authorization: Bearer {{employee_token}}
Content-Type: application/json

```json request
{ "kind": "STOLEN", "productNumber": "75423" }
```

**response:**
Status: 201

```json response
{
  "processingId": "{{thirdProcessingId}}",
  "state": "onHold",
  "assignee": "{{assignee}}",
  "positions": [
    {
      "productNumber": "75423",
      "quantity": 1,
      "state": "awaitingScan"
    }
  ],
  "parcel": null,
  "issue": {
    "issueId": "ISS-2026-0002",
    "kind": "STOLEN",
    "productNumber": "75423",
    "reportedBy": "{{assignee}}",
    "reportedAt": "2026-11-19T09:31:12Z",
    "closedAt": null
  },
  "openIssues": 1,
  "issueId": "ISS-2026-0002",
  "orderState": "onHold"
}
```

**capture thirdIssueId:** $.issueId
**ignore:**
- $.issue.issueId
- $.issueId
- $.issue.reportedAt

## 25. An issue the request does not name stays open and blocks the resume

The employee scope may call this one too.

**HTTP request: POST {{base_url}}/processing/{{thirdProcessingId}}/hold/resume**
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

## 26. Customer state view (element 18) — no employee, no issue, no amount

The legs are the carrier's: the registration leg must be present, its instant is the service's clock
(excluded), and any later leg the carrier reported is allowed.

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

## 27. Unknown resources — 404 with the contract's own code

**HTTP request: GET {{base_url}}/processing/OP-DOES-NOT-EXIST**
Authorization: Bearer {{employee_token}}

**response:**
Status: 404

```json response
{
  "error": "PROCESSING_NOT_FOUND"
}
```

## 28. The third order's issue is closed — the reset that lets the second run pass

This request is an addition: the original assumed `OP-2026-0003` already stood with an open issue and
left it open. Left open, it would sit in the next run's dashboard (step 19) and in the resume refusal
of a later run, so the scenario closes it at the end.

**HTTP request: POST {{base_url}}/processing/{{thirdProcessingId}}/hold/resume**
Authorization: Bearer {{employee_token}}
Content-Type: application/json

```json request
{ "closedIssueIds": ["{{thirdIssueId}}"] }
```

**response:**
Status: 200

```json response
{
  "processingId": "{{thirdProcessingId}}",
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
  "openIssues": 0,
  "closedIssueIds": [
    "{{thirdIssueId}}"
  ]
}
```
