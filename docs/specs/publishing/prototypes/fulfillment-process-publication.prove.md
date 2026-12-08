# Order intake publishes the processing snapshot — publication contract (element 11, R6)

The claim this document makes is one-directional: **one order-intake REST call leaves exactly one record
on `fulfillment-process`, keyed by the `processingId` it answered with, and its value is the
`ProcessingMessage` snapshot of that aggregate.** The HTTP half alone is not the claim —
`services/fulfillment/e2e/fulfillment-api.hurl` owns the order-intake contract and asserts far more about
it. What is added here is only what a REST assertion cannot see: the record on the broker.

```bash
# from this directory; the cluster is expected up (`run-apps deploy`) and the topics to exist
# (`pgoutbox.sh up <service>`). The token is the only value that cannot live here.
prove run fulfillment-process-publication.prove.md \
  --config prove.yaml --env local \
  --var shopping_token:"$FULFILLMENT_SHOPPING_TOKEN" --var order_hash:"sha256:$(date +%s)"

prove validate *.prove.md        # offline: no cluster, no token
prove explain  fulfillment-process-publication.prove.md --format json   # what a step will do
```

The token comes from `run-apps auth`, which writes `.agents/runtime/tokens.env`; a per-run `order_hash`
keeps the call from being a replay.

Environment values travel as `--var` (`base_url`, `shopping_token`, `order_hash`), and the defaults in
`**vars:**` below lose to them: a document's `**vars:**` block outranks `prove.yaml`'s `env.local`, so a
dropped `--var` shows up as a request against the wrong port or as a replayed order, not as a silent
fallback. The order hash is minted per run: a fixed hash would make the call a *replay* on the second run
of the day and the `201` below would never appear again.

A Kafka `expect` step reads its topic from the **high watermark the run started at**, so it sees only what
this run produced. That is why no step here asserts "nothing was published" — absence is a timeout, not a
claim; the no-op case lives in `KafkaIntegrationTest`.

**vars:**
- base_url: http://127.0.0.1:8081
- shopping_token: override-with---var-shopping_token
- order_hash: override-with---var-order_hash

## 1. A new order is a changed save

`201`, and the `processingId` the response carries is the key step 2 reads.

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

## 2. The snapshot arrives on fulfillment-process

One record, filtered to this aggregate, byte-equal to the snapshot the save produced.

**timeout: 20s**
**filter by body:** $.processingId.value = "{{processingId}}"

**kafka expect: fulfillment-process**

```json
{
  "processingId": {
    "value": "{{processingId}}"
  },
  "order": {
    "orderHash": "{{order_hash}}",
    "placedAt": "2026-11-19T09:31:12Z",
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
    "payment": {
      "methodCode": "PAY_DEFERRED"
    },
    "invoicing": {
      "buyerName": "Jan Kowalski",
      "nip": null,
      "address": {
        "street": "ul. Mineralna 5A",
        "city": "Kraków",
        "postalCode": "30-001",
        "country": "PL"
      }
    }
  },
  "orderHash": "{{order_hash}}",
  "assignee": null,
  "state": "PENDING",
  "heldState": null,
  "positions": [
    {
      "productNumber": "75423",
      "name": "LEGO X-Wing 75423",
      "quantity": 1,
      "state": "PENDING"
    }
  ],
  "parcelId": null,
  "issues": []
}
```
