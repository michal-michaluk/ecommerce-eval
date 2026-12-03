# Checkout HTTP API — contract (element 11)

The `prove` scenario **is** the spec for the four routes of this slice: every request body, every golden, every refusal.
Paths are keyed by `basketId` because that is the only identity the client already holds (basket D32);
`checkoutId` is answered by checkout's own routes and by none of the basket's (element 11 §1, `kernel/CheckoutHandover.java:6-10`);
the authority is `SCOPE_customer` on all four (basket D27); `B-9c41` / `CO-7e21b9a4` / `OP-2026-0002` are this scenario's own
example identities, distinct from element 03's instance B (`B-7f3a` / `CO-3f7a91c4` / `OP-2026-0001`), because one checkout
carries one order (element 06 RULE-3); money is `{ "amount": <long>, "currency": "PLN", "kind":
"charge" | "discount" }` with `amount` in units of 10^-(decimals+1) (basket D34 — `99,89 zł` is `99890`); a `difference`
carries element 08's `direction` and a two-field amount; one delivery per checkout (D21); the configured delivery list is
exactly `ALLEGRO_ONE_BOX` (point, charged `0`, with `listPrice` `10490` struck beside it — D32) and `COURIER` (address, `14990`, `listPrice: null`, no strike) — `INPOST_LOCKER` in step 10 is deliberately a
code the configuration does not carry, which is what makes an unknown-code refusal provable; the refusal codes are element
10's, element 09's, element 07's and element 12's, and the ones that need a fault switch are named in element 11 §"What the
scenario proves, and where the rest is proven". `paidTotal` is the view's one charged amount: `null` while the checkout is
`open` (steps 6, 12 and 15, before the confirmation), and from the freeze on exactly `repricedTotals.totalWithDelivery` —
`164880` in steps 18 and 21, the D28 equality the order was paid at. A golden is a whole body wherever a step owns one; the
steps that assert less say so themselves, by their own `ignore:` list (steps 1, 5, 6, 9, 14, 16, 17, 19, 21) or by a bare
status (steps 2–4, 22–23).

Steps 1–4 are the **basket's** contract, run to produce the content this slice consumes, and step 5 is the in-process handover
of basket 09 exposed by its own route: both are asserted in `docs/specs/basket/prototypes/basket-api.prove.md` (steps 1–4, 18),
so step 1 here asserts less than the basket's own golden — the one basket row, with its id captured away — while steps 2–4 assert the
basket body this run builds on, goldens copied verbatim from that contract (including the `confirm_at` probe that makes their
dates deterministic), and step 5 asserts the handover body this slice
consumes: its `selection` and `totals` are the input every golden below re-prices.

```bash
# from docs/specs/checkout. Step 1 is the service's first JWKS fetch, so pass a generous timeout.
# The two tokens are the ones `run-apps auth` mints (SHOPPING_CUSTOMER_TOKEN for the customer user,
# SHOPPING_SERVICE_TOKEN for realm `shopping`'s `service` user — the identity step 23 must be refused as).
prove validate prototypes/checkout-api.prove.md    # offline gate: exit 0, empty stdout
prove explain  prototypes/checkout-api.prove.md --config prototypes/prove.yaml
prove run prototypes/checkout-api.prove.md --config prototypes/prove.yaml \
    --var base_url:http://127.0.0.1:8082 \
    --var customer_token:"$SHOPPING_CUSTOMER_TOKEN" \
    --var service_token:"$SHOPPING_SERVICE_TOKEN"
```

**vars:**
- base_url: http://127.0.0.1:8082
- customer_token: override-with---var-customer_token
- service_token: override-with---var-service_token

## 1. The customer's active basket — the checkout's key (basket D29)

**HTTP request: GET {{base_url}}/baskets**
Authorization: Bearer {{customer_token}}

**response:**
Status: 200

```json response
{
  "baskets": [
    {
      "basketId": "B-9c41",
      "state": "active",
      "currency": "PLN"
    }
  ]
}
```

**capture basketId:** $.baskets[0].basketId
**ignore:**
- $.baskets[*].basketId

## 2. Clear the basket — the content this scenario prices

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
## 3. Add the first offer — one unit at 99,89 zł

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
      "title": "Fixture offer OF-1001",
      "picture": "https://fixture.invalid/of-1001.png",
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

## 4. Add the second offer — one unit at 64,99 zł, same seller (one shipment)

**HTTP request: PATCH {{base_url}}/baskets/{{basketId}}/items/OF-1002?confirm_at=2026-12-02T17:40**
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
      "title": "Fixture offer OF-1001",
      "picture": "https://fixture.invalid/of-1001.png",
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
    },
    {
      "offerId": "OF-1002",
      "seller": "UGREEN_POLSKA",
      "title": "Fixture offer OF-1002",
      "picture": "https://fixture.invalid/of-1002.png",
      "quantity": 1,
      "selected": true,
      "availability": {
        "status": "available",
        "stale": false
      },
      "currentPrice": {
        "amount": 64990,
        "currency": "PLN",
        "kind": "charge"
      },
      "discount": {
        "amount": 0,
        "currency": "PLN",
        "kind": "discount"
      },
      "lineTotal": {
        "amount": 64990,
        "currency": "PLN",
        "kind": "charge"
      }
    }
  ],
  "shipments": [
    {
      "seller": "UGREEN_POLSKA",
      "items": [
        "OF-1001",
        "OF-1002"
      ],
      "productValue": {
        "amount": 164880,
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
      "amount": 164880,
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
      "amount": 174870,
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

## 5. Hand the basket over — the checkout is opened in-process (basket 09, D32)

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
    "OF-1001",
    "OF-1002"
  ],
  "totals": {
    "productValue": {
      "amount": 164880,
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
      "amount": 174870,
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

## 6. Read the open checkout — one answer renders the whole page (D10 pull, element 01)

**HTTP request: GET {{base_url}}/checkouts/{{basketId}}**
Authorization: Bearer {{customer_token}}

**response:**
Status: 200

```json response
{
  "basketId": "{{basketId}}",
  "checkoutId": "CO-7e21b9a4",
  "state": "open",
  "revision": {{revision}},
  "currency": "PLN",
  "lines": [
    {
      "offerId": "OF-1001",
      "productNumber": "75423",
      "name": "LEGO Star Wars X-Wing",
      "seller": "UGREEN_POLSKA",
      "quantity": 1,
      "handoverPrice": {
        "amount": 99890,
        "currency": "PLN",
        "kind": "charge"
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
      },
      "state": "repriced"
    },
    {
      "offerId": "OF-1002",
      "productNumber": "75375",
      "name": "LEGO Sokół Millennium",
      "seller": "UGREEN_POLSKA",
      "quantity": 1,
      "handoverPrice": {
        "amount": 64990,
        "currency": "PLN",
        "kind": "charge"
      },
      "currentPrice": {
        "amount": 64990,
        "currency": "PLN",
        "kind": "charge"
      },
      "discount": {
        "amount": 0,
        "currency": "PLN",
        "kind": "discount"
      },
      "lineTotal": {
        "amount": 64990,
        "currency": "PLN",
        "kind": "charge"
      },
      "state": "repriced"
    }
  ],
  "repricedTotals": {
    "productValue": {
      "amount": 164880,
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
      "amount": 174870,
      "currency": "PLN",
      "kind": "charge"
    }
  },
  "paidTotal": null,
  "order": null,
  "difference": {
    "productValue": {
      "direction": "same",
      "amount": {
        "amount": 0,
        "currency": "PLN"
      }
    },
    "delivery": {
      "direction": "same",
      "amount": {
        "amount": 0,
        "currency": "PLN"
      }
    },
    "totalWithDelivery": {
      "direction": "same",
      "amount": {
        "amount": 0,
        "currency": "PLN"
      }
    }
  },
  "deliveryOptions": [
    {
      "methodCode": "ALLEGRO_ONE_BOX",
      "name": "Allegro Delivery",
      "kind": "point",
      "price": {
        "amount": 0,
        "currency": "PLN",
        "kind": "charge"
      },
      "listPrice": {
        "amount": 10490,
        "currency": "PLN",
        "kind": "charge"
      },
      "promise": "dostawa jutro – kup do 17:50",
      "feasible": true,
      "reason": null
    },
    {
      "methodCode": "COURIER",
      "name": "Kurier",
      "kind": "address",
      "price": {
        "amount": 14990,
        "currency": "PLN",
        "kind": "charge"
      },
      "listPrice": null,
      "promise": "dostawa 1–2 dni robocze",
      "feasible": true,
      "reason": null
    }
  ],
  "delivery": null,
  "recipient": null,
  "guard": {
    "ready": false,
    "reasons": [
      "DELIVERY_NOT_CHOSEN",
      "RECIPIENT_MISSING"
    ],
    "missing": [
      "recipient"
    ]
  }
}
```

**capture checkoutId:** $.checkoutId
**ignore:**
- $.checkoutId

## 7. Confirm an unfinished checkout — 422, element 10 names what is missing (element 03 RULE-9)

**HTTP request: POST {{base_url}}/checkouts/{{basketId}}/confirmation**
Authorization: Bearer {{customer_token}}
Content-Type: application/json

```json request
{
  "revision": {{revision}}
}
```

**response:**
Status: 422

```json response
{
  "error": "CHECKOUT_NOT_READY",
  "reasons": [
    "DELIVERY_NOT_CHOSEN",
    "RECIPIENT_MISSING"
  ],
  "missing": [
    "recipient"
  ]
}
```

## 8. Confirm a page a newer handover replaced — 409, nothing changed (element 03 RULE-5, D25)

`revision: 1` is older than any handed-over basket holds in any run: a fresh basket opens at revision `0`
(`BasketEditor.java:46`), each add bumps it (`:74`), the handover bumps it (`:263`) and step 2's clear bumps it only when it
removes a row (`:243-249`) — so the floor is `3`, and `1` is below it. The `heldRevision` in the golden is the captured one,
which is what makes the comparison observable rather than assumed.

**HTTP request: POST {{base_url}}/checkouts/{{basketId}}/confirmation**
Authorization: Bearer {{customer_token}}
Content-Type: application/json

```json request
{
  "revision": 1
}
```

**response:**
Status: 409

```json response
{
  "error": "HANDOVER_STALE",
  "revision": 1,
  "heldRevision": {{revision}}
}
```

## 9. Confirm without a revision — 400, the command does not read as itself (element 11 §4)

**HTTP request: POST {{base_url}}/checkouts/{{basketId}}/confirmation**
Authorization: Bearer {{customer_token}}
Content-Type: application/json

```json request
{}
```

**response:**
Status: 400

```json response
{
  "errors": [
    {
      "field": "revision"
    }
  ]
}
```

**ignore:**
- $.errors[*].message

## 10. Choose a method the configured catalogue does not carry — 422 (element 09 M1)

**HTTP request: PATCH {{base_url}}/checkouts/{{basketId}}/delivery**
Authorization: Bearer {{customer_token}}
Content-Type: application/json

```json request
{
  "methodCode": "INPOST_LOCKER",
  "location": {
    "kind": "PICKUP_POINT",
    "pointId": "POINT-WRO-001"
  }
}
```

**response:**
Status: 422

```json response
{
  "error": "DELIVERY_METHOD_UNKNOWN",
  "methodCode": "INPOST_LOCKER"
}
```

## 11. Choose a pickup point without a point — 422, element 09's `LOCATION_REQUIRED` (M4)

**HTTP request: PATCH {{base_url}}/checkouts/{{basketId}}/delivery**
Authorization: Bearer {{customer_token}}
Content-Type: application/json

```json request
{
  "methodCode": "ALLEGRO_ONE_BOX",
  "location": {
    "kind": "PICKUP_POINT"
  }
}
```

**response:**
Status: 422

```json response
{
  "error": "DELIVERY_LOCATION_MISSING",
  "methodCode": "ALLEGRO_ONE_BOX"
}
```

## 12. Choose the delivery — its price replaces the handover's, the total follows (D16, D21)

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
  "checkoutId": "{{checkoutId}}",
  "state": "open",
  "revision": {{revision}},
  "currency": "PLN",
  "lines": [
    {
      "offerId": "OF-1001",
      "productNumber": "75423",
      "name": "LEGO Star Wars X-Wing",
      "seller": "UGREEN_POLSKA",
      "quantity": 1,
      "handoverPrice": {
        "amount": 99890,
        "currency": "PLN",
        "kind": "charge"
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
      },
      "state": "repriced"
    },
    {
      "offerId": "OF-1002",
      "productNumber": "75375",
      "name": "LEGO Sokół Millennium",
      "seller": "UGREEN_POLSKA",
      "quantity": 1,
      "handoverPrice": {
        "amount": 64990,
        "currency": "PLN",
        "kind": "charge"
      },
      "currentPrice": {
        "amount": 64990,
        "currency": "PLN",
        "kind": "charge"
      },
      "discount": {
        "amount": 0,
        "currency": "PLN",
        "kind": "discount"
      },
      "lineTotal": {
        "amount": 64990,
        "currency": "PLN",
        "kind": "charge"
      },
      "state": "repriced"
    }
  ],
  "repricedTotals": {
    "productValue": {
      "amount": 164880,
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
      "amount": 164880,
      "currency": "PLN",
      "kind": "charge"
    }
  },
  "paidTotal": null,
  "order": null,
  "difference": {
    "productValue": {
      "direction": "same",
      "amount": {
        "amount": 0,
        "currency": "PLN"
      }
    },
    "delivery": {
      "direction": "cheaper",
      "amount": {
        "amount": 9990,
        "currency": "PLN"
      }
    },
    "totalWithDelivery": {
      "direction": "cheaper",
      "amount": {
        "amount": 9990,
        "currency": "PLN"
      }
    }
  },
  "deliveryOptions": [
    {
      "methodCode": "ALLEGRO_ONE_BOX",
      "name": "Allegro Delivery",
      "kind": "point",
      "price": {
        "amount": 0,
        "currency": "PLN",
        "kind": "charge"
      },
      "listPrice": {
        "amount": 10490,
        "currency": "PLN",
        "kind": "charge"
      },
      "promise": "dostawa jutro – kup do 17:50",
      "feasible": true,
      "reason": null
    },
    {
      "methodCode": "COURIER",
      "name": "Kurier",
      "kind": "address",
      "price": {
        "amount": 14990,
        "currency": "PLN",
        "kind": "charge"
      },
      "listPrice": null,
      "promise": "dostawa 1–2 dni robocze",
      "feasible": true,
      "reason": null
    }
  ],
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
  "recipient": null,
  "guard": {
    "ready": false,
    "reasons": [
      "RECIPIENT_MISSING"
    ],
    "missing": [
      "recipient"
    ]
  }
}
```

## 13. Ask for an invoice without a NIP — 422, element 10's C4 refused at the write (D12)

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
    "needed": true,
    "buyerName": "Bottega sp. z o.o."
  }
}
```

**response:**
Status: 422

```json response
{
  "error": "INVOICING_DATA_INCOMPLETE",
  "reasons": [
    "INVOICING_NIP_MISSING"
  ],
  "missing": [
    "invoice.nip"
  ]
}
```

## 14. Save a recipient with no phone — 400, the framework names the component

**HTTP request: PATCH {{base_url}}/checkouts/{{basketId}}/recipient**
Authorization: Bearer {{customer_token}}
Content-Type: application/json

```json request
{
  "name": "Celina Klient",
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
Status: 400

```json response
{
  "errors": [
    {
      "field": "phone"
    }
  ]
}
```

**ignore:**
- $.errors[*].message

## 15. Save the recipient and the invoicing data — the guard is satisfied (element 03 `SaveRecipient`, D14, D12)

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
    "needed": true,
    "buyerName": "Bottega sp. z o.o.",
    "nip": "8992740123"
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
  "lines": [
    {
      "offerId": "OF-1001",
      "productNumber": "75423",
      "name": "LEGO Star Wars X-Wing",
      "seller": "UGREEN_POLSKA",
      "quantity": 1,
      "handoverPrice": {
        "amount": 99890,
        "currency": "PLN",
        "kind": "charge"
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
      },
      "state": "repriced"
    },
    {
      "offerId": "OF-1002",
      "productNumber": "75375",
      "name": "LEGO Sokół Millennium",
      "seller": "UGREEN_POLSKA",
      "quantity": 1,
      "handoverPrice": {
        "amount": 64990,
        "currency": "PLN",
        "kind": "charge"
      },
      "currentPrice": {
        "amount": 64990,
        "currency": "PLN",
        "kind": "charge"
      },
      "discount": {
        "amount": 0,
        "currency": "PLN",
        "kind": "discount"
      },
      "lineTotal": {
        "amount": 64990,
        "currency": "PLN",
        "kind": "charge"
      },
      "state": "repriced"
    }
  ],
  "repricedTotals": {
    "productValue": {
      "amount": 164880,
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
      "amount": 164880,
      "currency": "PLN",
      "kind": "charge"
    }
  },
  "paidTotal": null,
  "order": null,
  "difference": {
    "productValue": {
      "direction": "same",
      "amount": {
        "amount": 0,
        "currency": "PLN"
      }
    },
    "delivery": {
      "direction": "cheaper",
      "amount": {
        "amount": 9990,
        "currency": "PLN"
      }
    },
    "totalWithDelivery": {
      "direction": "cheaper",
      "amount": {
        "amount": 9990,
        "currency": "PLN"
      }
    }
  },
  "deliveryOptions": [
    {
      "methodCode": "ALLEGRO_ONE_BOX",
      "name": "Allegro Delivery",
      "kind": "point",
      "price": {
        "amount": 0,
        "currency": "PLN",
        "kind": "charge"
      },
      "listPrice": {
        "amount": 10490,
        "currency": "PLN",
        "kind": "charge"
      },
      "promise": "dostawa jutro – kup do 17:50",
      "feasible": true,
      "reason": null
    },
    {
      "methodCode": "COURIER",
      "name": "Kurier",
      "kind": "address",
      "price": {
        "amount": 14990,
        "currency": "PLN",
        "kind": "charge"
      },
      "listPrice": null,
      "promise": "dostawa 1–2 dni robocze",
      "feasible": true,
      "reason": null
    }
  ],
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
      "needed": true,
      "buyerName": "Bottega sp. z o.o.",
      "nip": "8992740123"
    }
  },
  "guard": {
    "ready": true,
    "reasons": [],
    "missing": []
  }
}
```

## 16. KUPUJĘ I PŁACĘ — the order is placed once (`[SRT 86-91]`, element 03 `Confirm()`, D13)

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

**capture orderHash:** $.order.orderHash
**capture placedAt:** $.order.placedAt
**capture processingId:** $.order.fulfilment.processingId
**ignore:**
- $.order.orderHash
- $.order.placedAt
- $.order.fulfilment.processingId

## 17. A repeated confirm — 200 duplicate, the same order, never a second one (element 03 RULE-12, D13)

**HTTP request: POST {{base_url}}/checkouts/{{basketId}}/confirmation**
Authorization: Bearer {{customer_token}}
Content-Type: application/json

```json request
{
  "revision": {{revision}}
}
```

**response:**
Status: 200

```json response
{
  "basketId": "{{basketId}}",
  "checkoutId": "{{checkoutId}}",
  "state": "ordered",
  "order": {
    "orderHash": "{{orderHash}}",
    "placedAt": "2026-11-26T10:14:07Z",
    "fulfilment": {
      "processingId": "{{processingId}}",
      "state": "pending",
      "duplicate": true
    }
  }
}
```

**ignore:**
- $.order.placedAt

## 18. Read the checkout after the order — state `ordered`, the page is now a receipt (element 02)

**HTTP request: GET {{base_url}}/checkouts/{{basketId}}**
Authorization: Bearer {{customer_token}}

**response:**
Status: 200

```json response
{
  "basketId": "{{basketId}}",
  "checkoutId": "{{checkoutId}}",
  "state": "ordered",
  "revision": {{revision}},
  "currency": "PLN",
  "lines": [
    {
      "offerId": "OF-1001",
      "productNumber": "75423",
      "name": "LEGO Star Wars X-Wing",
      "seller": "UGREEN_POLSKA",
      "quantity": 1,
      "handoverPrice": {
        "amount": 99890,
        "currency": "PLN",
        "kind": "charge"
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
      },
      "state": "repriced"
    },
    {
      "offerId": "OF-1002",
      "productNumber": "75375",
      "name": "LEGO Sokół Millennium",
      "seller": "UGREEN_POLSKA",
      "quantity": 1,
      "handoverPrice": {
        "amount": 64990,
        "currency": "PLN",
        "kind": "charge"
      },
      "currentPrice": {
        "amount": 64990,
        "currency": "PLN",
        "kind": "charge"
      },
      "discount": {
        "amount": 0,
        "currency": "PLN",
        "kind": "discount"
      },
      "lineTotal": {
        "amount": 64990,
        "currency": "PLN",
        "kind": "charge"
      },
      "state": "repriced"
    }
  ],
  "repricedTotals": {
    "productValue": {
      "amount": 164880,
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
      "amount": 164880,
      "currency": "PLN",
      "kind": "charge"
    }
  },
  "paidTotal": {
    "amount": 164880,
    "currency": "PLN",
    "kind": "charge"
  },
  "order": {
    "orderHash": "{{orderHash}}",
    "placedAt": "{{placedAt}}",
    "fulfilment": {
      "processingId": "{{processingId}}",
      "state": "pending",
      "duplicate": false
    }
  },
  "difference": {
    "productValue": {
      "direction": "same",
      "amount": {
        "amount": 0,
        "currency": "PLN"
      }
    },
    "delivery": {
      "direction": "cheaper",
      "amount": {
        "amount": 9990,
        "currency": "PLN"
      }
    },
    "totalWithDelivery": {
      "direction": "cheaper",
      "amount": {
        "amount": 9990,
        "currency": "PLN"
      }
    }
  },
  "deliveryOptions": [
    {
      "methodCode": "ALLEGRO_ONE_BOX",
      "name": "Allegro Delivery",
      "kind": "point",
      "price": {
        "amount": 0,
        "currency": "PLN",
        "kind": "charge"
      },
      "listPrice": {
        "amount": 10490,
        "currency": "PLN",
        "kind": "charge"
      },
      "promise": "dostawa jutro – kup do 17:50",
      "feasible": true,
      "reason": null
    },
    {
      "methodCode": "COURIER",
      "name": "Kurier",
      "kind": "address",
      "price": {
        "amount": 14990,
        "currency": "PLN",
        "kind": "charge"
      },
      "listPrice": null,
      "promise": "dostawa 1–2 dni robocze",
      "feasible": true,
      "reason": null
    }
  ],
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
      "needed": true,
      "buyerName": "Bottega sp. z o.o.",
      "nip": "8992740123"
    }
  },
  "guard": {
    "ready": true,
    "reasons": [],
    "missing": []
  }
}
```

## 19. The basket is archived by `ordered` — the checkout no longer holds it (D23, element 03 RULE-11)

**HTTP request: GET {{base_url}}/baskets/{{basketId}}**
Authorization: Bearer {{customer_token}}

**response:**
Status: 200

```json response
{
  "basketId": "{{basketId}}",
  "state": "archived",
  "currency": "PLN"
}
```

**ignore:**
- $.items
- $.shipments
- $.totals
- $.deliveryEstimates

## 20. Change the delivery of an ordered checkout — 422, the order is immutable (`[SRT 98-108]`, element 03 RULE-10)

**HTTP request: PATCH {{base_url}}/checkouts/{{basketId}}/delivery**
Authorization: Bearer {{customer_token}}
Content-Type: application/json

```json request
{
  "methodCode": "COURIER",
  "location": {
    "kind": "ADDRESS"
  }
}
```

**response:**
Status: 422

```json response
{
  "error": "CHECKOUT_NOT_OPEN"
}
```

## 21. The refusal changed nothing — the view still answers what the customer saved (D14, element 03 RULE-10)

**HTTP request: GET {{base_url}}/checkouts/{{basketId}}**
Authorization: Bearer {{customer_token}}

**response:**
Status: 200

```json response
{
  "basketId": "{{basketId}}",
  "checkoutId": "{{checkoutId}}",
  "state": "ordered",
  "revision": {{revision}},
  "paidTotal": {
    "amount": 164880,
    "currency": "PLN",
    "kind": "charge"
  },
  "order": {
    "orderHash": "{{orderHash}}",
    "placedAt": "{{placedAt}}",
    "fulfilment": {
      "processingId": "{{processingId}}",
      "state": "pending",
      "duplicate": false
    }
  },
  "delivery": {
    "methodCode": "ALLEGRO_ONE_BOX"
  },
  "recipient": {
    "name": "Celina Klient",
    "invoice": {
      "nip": "8992740123"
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
- $.currency
- $.lines
- $.repricedTotals
- $.difference
- $.deliveryOptions
- $.delivery.price
- $.delivery.location
- $.recipient.phone
- $.recipient.address
- $.recipient.invoice.needed
- $.recipient.invoice.buyerName

## 22. No token — 401, empty body (element 11 §Route table)

**HTTP request: GET {{base_url}}/checkouts/{{basketId}}**

**response:**
Status: 401

## 23. A service token on a customer route — 403, empty body (basket D27, Q13's identity)

**HTTP request: GET {{base_url}}/checkouts/{{basketId}}**
Authorization: Bearer {{service_token}}

**response:**
Status: 403

## 24. A basket nobody handed over — 404, never 403 (D68 ownership)

**HTTP request: GET {{base_url}}/checkouts/B-0000**
Authorization: Bearer {{customer_token}}

**response:**
Status: 404

```json response
{
  "error": "CHECKOUT_NOT_FOUND",
  "basketId": "B-0000"
}
```
