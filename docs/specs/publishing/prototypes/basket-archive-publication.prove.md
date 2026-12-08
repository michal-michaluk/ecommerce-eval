# The archived basket publishes a tombstone — publication contract (element 07, R6)

The claim this document makes is the one `basket-publication.prove.md` could not: **a confirmed order archives
its basket, and the archive save publishes a record with a null value — a Kafka tombstone — keyed by the
`basketId` the confirmation answered with, instead of a snapshot, so the compacted topic forgets the key.**
Nothing is deleted anywhere: `CheckoutProcessService.ordered` hands the basket to `BasketArchiveService`,
`BasketEditor.archive()` moves the state to `archived` with no event of its own, and the save's
`KafkaIntegration` reads the state off the snapshot and calls `outbox.delete(TOPIC, basketId)` — a row
whose `payload` is NULL, which the CDC sidecar turns into a record with `valueSize: -1`.

Both halves are here: the confirmation is an HTTP step and the tombstone is a `**kafka expect:**` step.0 answers `transport-unavailable` — *driver "kafka" is not built in this release*. Six of the
seven calls are the shortest path this service offers to an archived basket — a basket with nothing selected
is refused at the handover, a checkout without delivery and recipient at the confirmation — and the seventh,
step 2's clear, is there to make the next golden true whatever a previous run left behind. None of them is
here to re-test checkout — `docs/specs/checkout/prototypes/checkout-api.prove.md` owns every one of these
routes, with 24 steps and their whole bodies. The goldens below are copied from it, cut down to what the
archive needs.

```bash
# from this directory; the cluster is expected up and the topics to exist already
prove run basket-archive-publication.prove.md --config prove.yaml --env local

prove validate *.prove.md        # offline: no cluster, no token
```

`base_url` and `customer_token` travel as `--var` from the gate; the defaults below are placeholders that
must lose to it, because a document's `**vars:**` block outranks `prove.yaml`'s `env.local` — a dropped
`--var` shows up as a request against the wrong port, not as a silent config fallback.

**The guard is why steps 5 and 6 exist.** A confirmation of a checkout that has no delivery and no
recipient is refused `422` (`CheckoutGuard`, `docs/specs/checkout/prototypes/checkout-api.prove.md` steps 7,
12, 15), so an order needs both saved before step 7 can answer `201`. `invoice.needed: false` is the
smallest invoicing block the route accepts: `needed` is `@NotNull`, `buyerName` and `nip` are not.

**vars:**
- base_url: http://127.0.0.1:8082
- keycloak: http://127.0.0.1:18081

## 1. The token — logging in as the test user

No `--var`: the credentials are the realm's own dev fixtures (username = password, `client_secret` = `secret`),
the same ones `run-apps auth` mints tokens from. Logging in here is what makes the document self-contained.

**HTTP request: POST {{keycloak}}/realms/shopping/protocol/openid-connect/token**
Content-Type: application/x-www-form-urlencoded

```text request
grant_type=password&client_id=customer-client&client_secret=secret&username=customer&password=customer&scope=openid
```

**response:**
Status: 200

```json response
{}
```

**capture customer_token:** $.access_token
**ignore:**
- $

## 2. The basket exists on demand

`GET` captures the `basketId` every later call is keyed by, and the one the tombstone must be keyed by. The
service creates the basket when the customer has none (D29), so this call is also the first record a fresh
aggregate can have.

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

## 3. An empty basket is what the order starts from

Whatever a basket this customer already owns holds — a previous run, another contract's leftovers — this
`PATCH` removes it, so the content the order is placed on is the same in every run.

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

## 4. One line is what the order carries

A line is required one call earlier than the order: the handover refuses a basket with nothing selected
`422 NOTHING_SELECTED` (`BasketEditor.java:231-235`, `basket-api.prove.md` step 14), so the order needs one
line for step 4 to succeed.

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

## 5. The handover opens the checkout

The checkout is keyed by the same `basketId`, and this call is the only place the current `revision` can be
read — the confirmation must name it, and a revision the client guessed is refused `409` `HANDOVER_STALE`
(old) or `400` (absent): `docs/specs/checkout/prototypes/checkout-api.prove.md` steps 8 and 9.

**HTTP request: PATCH {{base_url}}/baskets/{{basketId}}/checkout**
Authorization: Bearer {{customer_token}}

**response:**
Status: 200

```json response
{
  "handoverId": "{{basketId}}",
  "basketId": "{{basketId}}",
  "createdAt": "2026-11-26T10:00:00Z",
  "customerId": "C-42",
  "currency": "PLN",
  "selection": [
    "OF-1001"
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
  }
}
```

**capture revision:** $.revision
**ignore:**
- $.createdAt
- $.customerId
- $.revision

## 6. The delivery is chosen

`ALLEGRO_ONE_BOX` is charged `0` and is a code the configuration carries, so the choice is accepted and the
guard's `DELIVERY_NOT_CHOSEN` reason disappears. The one field the next two steps need is `checkoutId`: it
is minted, so it is captured here and named in their goldens — both then speak about this checkout and no
other.

The `recipient` in this body is **not** claimed: the service remembers the last recipient per customer
(`DocumentLastRecipientRepository`), so a run after another one finds it pre-filled and the guard already
satisfied, while a run on a fresh customer finds both empty. Step 6 saves the same recipient either way,
and the guard is claimed there.

**HTTP request: PATCH {{base_url}}/checkouts/{{basketId}}/delivery**
Authorization: Bearer {{customer_token}}
Content-Type: application/json

```json request
{
  "methodCode": "ALLEGRO_ONE_BOX",
  "location": {
    "kind": "PICKUP_POINT",
    "pointId": "POINT-WRO-001"
  }
}
```

**response:**
Status: 200

```json response
{
  "basketId": "{{basketId}}",
  "checkoutId": "CO-7e21b9a4",
  "state": "open",
  "revision": {{revision}},
  "currency": "PLN",
  "paidTotal": null,
  "order": null,
  "delivery": {
    "methodCode": "ALLEGRO_ONE_BOX",
    "price": {
      "amount": 0,
      "currency": "PLN",
      "kind": "charge"
    },
    "location": {
      "kind": "PICKUP_POINT",
      "pointId": "POINT-WRO-001"
    }
  }
}
```

**capture checkoutId:** $.checkoutId
**ignore:**
- $.checkoutId
- $.lines
- $.repricedTotals
- $.difference
- $.deliveryOptions
- $.recipient
- $.guard

## 7. The recipient completes the guard

The guard is satisfied here whatever step 5 found: `ready` is `true` and `missing` is empty, which is what
makes the next step a placement rather than a `422`.

**HTTP request: PATCH {{base_url}}/checkouts/{{basketId}}/recipient**
Authorization: Bearer {{customer_token}}
Content-Type: application/json

```json request
{
  "name": "Celina Klient",
  "phone": "+48504773082",
  "address": {
    "street": "Żwirki i Wigury 7/9",
    "city": "Wrocław",
    "postalCode": "54-621",
    "country": "PL"
  },
  "invoice": {
    "needed": false
  }
}
```

**response:**
Status: 200

```json response
{
  "basketId": "{{basketId}}",
  "checkoutId": "{{checkoutId}}",
  "state": "open",
  "revision": {{revision}},
  "currency": "PLN",
  "paidTotal": null,
  "order": null,
  "delivery": {
    "methodCode": "ALLEGRO_ONE_BOX",
    "price": {
      "amount": 0,
      "currency": "PLN",
      "kind": "charge"
    },
    "location": {
      "kind": "PICKUP_POINT",
      "pointId": "POINT-WRO-001"
    }
  },
  "recipient": {
    "name": "Celina Klient",
    "phone": "+48504773082",
    "address": {
      "street": "Żwirki i Wigury 7/9",
      "city": "Wrocław",
      "postalCode": "54-621",
      "country": "PL"
    },
    "invoice": {
      "needed": false,
      "buyerName": null,
      "nip": null
    }
  },
  "guard": {
    "ready": true,
    "reasons": [],
    "missing": []
  }
}
```

**ignore:**
- $.lines
- $.repricedTotals
- $.difference
- $.deliveryOptions

## 8. KUPUJĘ I PŁACZĘ — the order is placed and the basket is archived

`201` and `state: ordered` are the whole point of the sequence: this is the save that archives the basket.
Its answer names the basket it archived — captured as `confirmedBasketId`, because that is the key the
tombstone must carry — and the checkout it closed. The `orderHash`, `placedAt` and `processingId` are minted
per order; the gate's own fulfillment claim owns them.

Reading the topic straight after this response would be an absence read too early: the service deleted its
`outbox` row inside the transaction, and the sidecar publishes the tombstone afterwards, out of band. The
gate appends a **fence** row after this call and waits for that row's record on its own topic before it
claims anything about the tombstone, exactly as it does for every other save.

**HTTP request: POST {{base_url}}/checkouts/{{basketId}}/confirmation**
Authorization: Bearer {{customer_token}}
Content-Type: application/json

```json request
{
  "revision": {{revision}}
}
```

**response:**
Status: 201

```json response
{
  "basketId": "{{basketId}}",
  "checkoutId": "{{checkoutId}}",
  "state": "ordered",
  "order": {
    "orderHash": "sha256:4d0a7e19",
    "placedAt": "2026-11-26T10:14:07Z",
    "fulfilment": {
      "processingId": "OP-2026-0002",
      "state": "pending",
      "duplicate": false
    }
  }
}
```

**capture confirmedBasketId:** $.basketId
**ignore:**
- $.order.orderHash
- $.order.placedAt
- $.order.fulfilment.processingId

## 9. The archive is a tombstone on the topic

`archived` is the deletion: the listener turns that snapshot into a row with `payload = NULL`, and the
sidecar publishes a Kafka **tombstone** — the record's value is `null`, which is what makes a compacted
topic forget the key. No `filter by body` here: a tombstone has no body to filter on, and this run
publishes exactly one.

**timeout: 20s**
**filter by body:** $ = null

**kafka expect: basket**

```json
null
```
