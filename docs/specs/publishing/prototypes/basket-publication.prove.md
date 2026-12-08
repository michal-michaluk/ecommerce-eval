# The basket publishes its snapshot — publication contract (element 07, R6)

The claim is one-directional: **an adding `PATCH` leaves exactly one record on `basket`, whose value is
the `BasketMessage` snapshot after that save.** The HTTP contract itself is
`docs/specs/basket/prototypes/basket-api.prove.md`; this document carries only the two calls the record
needs.

A Kafka `expect` step reads from the high watermark the run started at, so it only sees what the run
produced. Two saves happen here — the basket is created on demand (D29) and then an item is added — so the
step filters on `$.lines[0].offerId`, a field only the second record carries. Without that filter the step
would match the creation record and compare it against the wrong golden.

No step asserts "an unchanged save published nothing": absence is a timeout, not a claim. That case is
`BasketOutboxTest`. Likewise "the topic is compacted" is a property of the topic, not of a message — it is
asserted where the topic is created (`cli/pgoutbox/scripts/pgoutbox.sh`).

```bash
# from this directory; the cluster is expected up and the topics to exist already
prove run basket-publication.prove.md --config prove.yaml --env local

prove validate *.prove.md        # offline: no cluster, no token
```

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

## 2. An active basket, created on demand (D29)

**HTTP request: GET {{base_url}}/baskets**
Authorization: Bearer {{customer_token}}

**response:**
Status: 200

```json response
{
  "baskets": [
    {
      "basketId": "B-0000",
      "state": "active",
      "currency": "PLN"
    }
  ]
}
```

**capture basketId:** $.baskets[0].basketId
**ignore:**
- $.baskets[*].basketId
- $.baskets[*].currency
- $.baskets[*].state

## 3. Clear the basket — every later golden is deterministic

A re-run must change something or nothing is published, so the item is removed first. This record carries
no line, so step 3's filter skips it.

**HTTP request: PATCH {{base_url}}/baskets/{{basketId}}/items?confirm_at=2026-12-08T12:00**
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
{}
```

**ignore:**
- $

## 4. Adding a line is a changed save

**HTTP request: PATCH {{base_url}}/baskets/{{basketId}}/items/OF-1001?confirm_at=2026-12-08T12:00**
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
{}
```

**ignore:**
- $

## 5. The snapshot arrives on basket

One record for this basket and this line; `revision` is the one field a re-run against an existing basket
moves, so it is ignored rather than guessed.

**timeout: 20s**
**filter by body:** $.lines[0].offerId = "OF-1001"

**kafka expect: basket**

```json
{
  "basketId": "{{basketId}}",
  "customerId": "00000000-0000-0000-0000-000000000000",
  "currency": "PLN",
  "state": "active",
  "lines": [
    {
      "offerId": "OF-1001",
      "quantity": 1,
      "selected": true
    }
  ],
  "revision": 0
}
```

**ignore:**
- $.customerId
- $.revision
