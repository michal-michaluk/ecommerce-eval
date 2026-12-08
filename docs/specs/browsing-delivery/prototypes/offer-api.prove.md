# Offer API — one offer and when it arrives (element 12)

The detail route element 03 renders: the `OfferContent` object (element 04) plus the `QuotedEta`
sentence (element 06). One request paints the whole page — no second call for the date.

**vars:**
- base_url: http://127.0.0.1:8082
- customer_token: override-with---var-customer_token

## 1. An offer is answered with its content and its delivery sentence

**HTTP request: GET {{base_url}}/offers/17215270927?confirm_at=2026-12-02T17:40**
Authorization: Bearer {{customer_token}}

**response:**
Status: 200

```json response
{
  "identity": {
    "offer_number": "17215270927",
    "title": "UGREEN Hub Adapter Stacja Revodok USB-C Do 3xUSB USB-C HDMI 4K 30Hz PD 100W",
    "brand": { "name": "UGREEN", "verified": false },
    "condition": "new",
    "breadcrumb": ["Allegro", "Elektronika", "Komputery", "Urządzenia sieciowe", "Huby USB"]
  },
  "variants": {
    "attributes": ["Kolor/Wzór", "Liczba portów"],
    "selected": ["Kolor/Wzór#1", "Liczba portów#5"],
    "offered": 14
  },
  "price": { "current": "85,67", "prior": null, "badge": "SMART" },
  "availability": "available",
  "seller": { "name": "Oficjalny sklep UGREEN", "account_type": "company", "recommends": "99,5" },
  "eta": { "eta_date": "2026-12-03", "line_shown": true, "cutoff": "kup do 18:00", "cost": { "amount": "0,00", "currency": "PLN" }, "free_when": "SMART" }
}
```


## 2. An out-of-stock offer keeps the page and hides the date

**HTTP request: GET {{base_url}}/offers/OUT-0001**
Authorization: Bearer {{customer_token}}

**response:**
Status: 200

```json response
{
  "identity": {
    "offer_number": "OUT-0001",
    "title": "seeded out-of-stock offer",
    "brand": null,
    "condition": null,
    "breadcrumb": []
  },
  "variants": { "attributes": [], "selected": [], "offered": null },
  "price": { "current": "19,99", "prior": null, "badge": null },
  "availability": "outOfStock",
  "seller": { "name": "seeded seller", "account_type": "company", "recommends": null },
  "eta": { "line_shown": false, "eta_date": null, "reason": "OUT_OF_STOCK" }
}
```


## 3. An offer nobody sells is a named refusal

**HTTP request: GET {{base_url}}/offers/00000000000**
Authorization: Bearer {{customer_token}}

**response:**
Status: 404

```json response
{ "error": "OFFER_NOT_FOUND", "offerId": "00000000000" }
```

## 4. A caller without the scope is refused before any read

**HTTP request: GET {{base_url}}/offers/17215270927**

**response:**
Status: 401
