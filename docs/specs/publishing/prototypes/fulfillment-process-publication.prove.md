# Order intake publishes the processing snapshot — publication contract (element 11, R6)

The claim this document makes is one-directional: **one order-intake REST call leaves exactly one record
on `fulfillment-process`, keyed by the `processingId` it answered with, and its value is the
`ProcessingMessage` snapshot of that aggregate; a replay that changes nothing leaves no second record.**
The HTTP half alone is not the claim — `services/fulfillment/e2e/fulfillment-api.hurl` already owns the
order-intake contract and asserts far more about it. What is added here is only what a REST assertion
cannot see, and the Kafka half is read back by `prove-publications.sh`, because a Kafka step in
`prove` 1.0.0 answers `transport-unavailable` — *driver "kafka" is not built in this release*.

```bash
# from docs/specs/publishing — mints the token and a fresh order hash, runs both documents, reads the topics
./prototypes/prove-publications.sh
prove validate prototypes/*.prove.md           # offline: no cluster, no token, no order hash
```

Every environment-specific value travels as `--var` — `base_url`, `shopping_token` and `order_hash` — and
the three defaults below are placeholders that must lose to it: a document's `**vars:**` block outranks
`prove.yaml`'s `env.local`, so a dropped `--var` shows up as a request against the wrong port or as a
replayed order, not as a silent config fallback. The order hash is minted per run and the two calls carry
the same one: a fixed hash would make the first call a *replay* on the second run of the day and the
`201` below would never appear again.

**vars:**
- base_url: http://127.0.0.1:8080
- shopping_token: override-with---var-shopping_token
- order_hash: override-with---var-order_hash

## 1. A new order is a changed save

`201` and one snapshot on the topic, keyed by the `processingId` the response carries.

**HTTP request: POST {{base_url}}/orders**
Authorization: Bearer {{shopping_token}}
Content-Type: application/json

```json request
{
  "orderHash": "{{order_hash}}",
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
  "processingId": "OP-2026-0000",
  "state": "pending"
}
```

**capture processingId:** $.processingId
**ignore:**
- $.processingId

## 2. The same order is an unchanged save

The `processingId` in the golden is the capture from step 1: a replay must answer with the *same*
aggregate, which is the half a Kafka read-back cannot prove on its own. The absence this step claims is
read on the topic, and only after the gate knows the sidecar is done with the call: the sidecar decodes
the WAL, so a row the save wrote cannot be observed by reading the table — the service deletes it in the
same transaction, and the table is empty after every commit. The gate appends a **fence** row of its own
after the call and waits for that row's record on its own topic; one producer, one partition, offset
order, so everything committed before the fence has been published by the time it arrives. Only then does
the topic's record count for the `processingId` and the key's last offset have to still be where step 1
left them. Reading the topic straight after the response would be an absence read too early — no evidence
at all.

**HTTP request: POST {{base_url}}/orders**
Authorization: Bearer {{shopping_token}}
Content-Type: application/json

```json request
{
  "orderHash": "{{order_hash}}",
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
  "duplicate": true,
  "state": "pending"
}
```
