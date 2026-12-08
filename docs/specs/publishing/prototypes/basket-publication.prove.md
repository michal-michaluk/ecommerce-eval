# The basket publishes its snapshot — publication contract (element 07, R6)

The claim this document makes is one-directional: **a basket save that changes something leaves exactly one
record on `basket`, keyed by the `basketId` it answered with, whose value is the `BasketMessage` snapshot
after that save; a `PATCH` that changes nothing leaves none.** One exception the transport defines and
no route below exercises: an **archive** save publishes a record with a null value (a tombstone) instead
of a snapshot, so the compacted topic forgets the key — that save has its own contract,
`basket-archive-publication.prove.md`, because the only route that reaches it is a confirmed order, and
driving one costs seven calls this document has no business making.** The basket HTTP contract itself is
`docs/specs/basket/prototypes/basket-api.prove.md` — 24 steps that own this API far better than a
publication prototype should try to. This document carries only the four calls the read-back needs, and
the Kafka half is read by `prove-publications.sh`, because a Kafka step in `prove` 1.0.0 answers
`transport-unavailable` — *driver "kafka" is not built in this release*.

```bash
# from docs/specs/publishing — mints the tokens, runs every document, reads every topic
./prototypes/prove-publications.sh
prove validate prototypes/*.prove.md           # offline: no cluster, no token
```

`base_url` and `customer_token` travel as `--var` from the gate; the defaults below are placeholders that
must lose to it, because a document's `**vars:**` block outranks `prove.yaml`'s `env.local` — a dropped
`--var` shows up as a request against the wrong port, not as a silent config fallback.

The two `PATCH` bodies are deliberately the *same* basket state: step 2 clears, step 3 adds one line,
step 4 repeats step 3 verbatim. Only the last one must leave the topic untouched, and the gate samples the
topic before and after it.

**vars:**
- base_url: http://127.0.0.1:8080
- customer_token: override-with---var-customer_token

## 1. The basket exists on demand

`GET` captures the `basketId` every record on the topic is keyed by; the service creates the basket on
demand (D29), so this call is also the first record a fresh aggregate can have.

**HTTP request: GET {{base_url}}/baskets**
Authorization: Bearer {{customer_token}}

**response:**
Status: 200

```json response
{
  "baskets": [
    {
      "basketId": "B-7f3a",
      "state": "active",
      "currency": "PLN"
    }
  ]
}
```

**capture basketId:** $.baskets[0].basketId
**ignore:**
- $.baskets[*].basketId

## 2. A clear is a changed save

Clearing is the save that makes the next golden deterministic: whatever a previous run left in the basket,
this call removes it, and the snapshot it publishes is the empty basket.

**HTTP request: PATCH {{base_url}}/baskets/{{basketId}}/items?confirm_at=2026-12-02T17:40**
Authorization: Bearer {{customer_token}}
Content-Type: application/json

```json request
{
  "scope": "all",
  "quantity": null
}
```

**response:**
Status: 200

```json response
{
  "basketId": "{{basketId}}",
  "state": "active",
  "currency": "PLN",
  "items": [],
  "shipments": [],
  "totals": {
    "productValue": {
      "amount": 0,
      "currency": "PLN",
      "kind": "charge"
    },
    "discountValue": {
      "amount": 0,
      "currency": "PLN",
      "kind": "discount"
    },
    "delivery": {
      "amount": 0,
      "currency": "PLN",
      "kind": "charge"
    },
    "totalWithDelivery": {
      "amount": 0,
      "currency": "PLN",
      "kind": "charge"
    }
  },
  "deliveryEstimates": []
}
```

## 3. An add is a changed save

The snapshot the topic must end on: one line, OF-1001 ×1.

**HTTP request: PATCH {{base_url}}/baskets/{{basketId}}/items/OF-1001?confirm_at=2026-12-02T17:40**
Authorization: Bearer {{customer_token}}
Content-Type: application/json

```json request
{
  "quantity": 1
}
```

**response:**
Status: 200

```json response
{
  "basketId": "{{basketId}}",
  "state": "active",
  "currency": "PLN",
  "items": [
    {
      "offerId": "OF-1001",
      "seller": "UGREEN_POLSKA",
      "quantity": 1,
      "selected": true,
      "availability": {
        "status": "available",
        "stale": false
      },
      "currentPrice": {
        "amount": 99890,
        "currency": "PLN",
        "kind": "charge"
      },
      "discount": {
        "amount": 0,
        "currency": "PLN",
        "kind": "discount"
      },
      "lineTotal": {
        "amount": 99890,
        "currency": "PLN",
        "kind": "charge"
      }
    }
  ],
  "shipments": [
    {
      "seller": "UGREEN_POLSKA",
      "items": [
        "OF-1001"
      ],
      "productValue": {
        "amount": 99890,
        "currency": "PLN",
        "kind": "charge"
      },
      "delivery": {
        "amount": 9990,
        "currency": "PLN",
        "kind": "charge"
      }
    }
  ],
  "totals": {
    "productValue": {
      "amount": 99890,
      "currency": "PLN",
      "kind": "charge"
    },
    "discountValue": {
      "amount": 0,
      "currency": "PLN",
      "kind": "discount"
    },
    "delivery": {
      "amount": 9990,
      "currency": "PLN",
      "kind": "charge"
    },
    "totalWithDelivery": {
      "amount": 109880,
      "currency": "PLN",
      "kind": "charge"
    }
  },
  "deliveryEstimates": [
    {
      "seller": "UGREEN_POLSKA",
      "eta_date": "2026-12-03",
      "dispatch_day": "2026-12-02",
      "transit_days": 1,
      "calendar": "PL-2026w48",
      "reason": null,
      "blocked_items": []
    }
  ]
}
```

**ignore:**
- $.items[*].title
- $.items[*].picture

## 4. The same PATCH is an unchanged save

The response is byte-identical to step 3, so the claim is that this save publishes no `outbox` row — a
snapshot is published per changed save, not per save. The claim is read on the topic, and only after the
gate knows the sidecar is done with the call: the sidecar decodes the WAL, and the service deletes its
row in the same transaction, so the table is empty after every commit and cannot speak about publication.
The gate appends a **fence** row of its own after the call and waits for that row's record on its own
topic; one producer, one partition, offset order, so everything committed before the fence has been
published by the time it arrives. Only then must the record count for this `basketId` and its last offset
still be where step 3 left them. Reading the topic straight after the response would be an absence read
too early — no evidence at all.

**HTTP request: PATCH {{base_url}}/baskets/{{basketId}}/items/OF-1001?confirm_at=2026-12-02T17:40**
Authorization: Bearer {{customer_token}}
Content-Type: application/json

```json request
{
  "quantity": 1
}
```

**response:**
Status: 200

```json response
{
  "basketId": "{{basketId}}",
  "state": "active",
  "currency": "PLN",
  "items": [
    {
      "offerId": "OF-1001",
      "seller": "UGREEN_POLSKA",
      "quantity": 1,
      "selected": true,
      "availability": {
        "status": "available",
        "stale": false
      },
      "currentPrice": {
        "amount": 99890,
        "currency": "PLN",
        "kind": "charge"
      },
      "discount": {
        "amount": 0,
        "currency": "PLN",
        "kind": "discount"
      },
      "lineTotal": {
        "amount": 99890,
        "currency": "PLN",
        "kind": "charge"
      }
    }
  ],
  "shipments": [
    {
      "seller": "UGREEN_POLSKA",
      "items": [
        "OF-1001"
      ],
      "productValue": {
        "amount": 99890,
        "currency": "PLN",
        "kind": "charge"
      },
      "delivery": {
        "amount": 9990,
        "currency": "PLN",
        "kind": "charge"
      }
    }
  ],
  "totals": {
    "productValue": {
      "amount": 99890,
      "currency": "PLN",
      "kind": "charge"
    },
    "discountValue": {
      "amount": 0,
      "currency": "PLN",
      "kind": "discount"
    },
    "delivery": {
      "amount": 9990,
      "currency": "PLN",
      "kind": "charge"
    },
    "totalWithDelivery": {
      "amount": 109880,
      "currency": "PLN",
      "kind": "charge"
    }
  },
  "deliveryEstimates": [
    {
      "seller": "UGREEN_POLSKA",
      "eta_date": "2026-12-03",
      "dispatch_day": "2026-12-02",
      "transit_days": 1,
      "calendar": "PL-2026w48",
      "reason": null,
      "blocked_items": []
    }
  ]
}
```

**ignore:**
- $.items[*].title
- $.items[*].picture
