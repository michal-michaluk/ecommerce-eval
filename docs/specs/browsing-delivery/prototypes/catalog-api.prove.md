# Catalog API — the category listing (element 10)

The listing route element 01 renders. One request, one `ResultSet` (element 05). Authority is the
customer's own token: `SCOPE_customer`, the only scope `services/shopping` knows today
(`services/shopping/src/main/java/shop/shopping/Scopes.java:10`).

**vars:**
- base_url: http://127.0.0.1:8082
- customer_token: override-with---var-customer_token

## 1. A category answers with the result set and its counts

**HTTP request: GET {{base_url}}/catalog/elektronika?page=1&sort=relevance**
Authorization: Bearer {{customer_token}}

**response:**
Status: 200

```json response
{
  "query": null,
  "total": 2000,
  "page": 1,
  "page_size": 60,
  "pages": 34,
  "sort": "relevance",
  "facets": [
    { "group": "Stan", "value": "nowe", "count": 1916 },
    { "group": "Stan", "value": "odnowione", "count": 84 }
  ],
  "applied": [],
  "items": [
    {
      "offer_number": "17215270927",
      "position": 1,
      "title": "UGREEN Hub Adapter Stacja Revodok USB-C",
      "photo": null,
      "other_options": null,
      "price": { "amount": 85670, "currency": "PLN", "kind": "charge" },
      "availability": "available",
      "sellers": null,
      "variants": null
    },
    {
      "offer_number": "15817326864",
      "position": 2,
      "title": "UGREEN Nexode Air 65W szara",
      "photo": null,
      "other_options": null,
      "price": { "amount": 97930, "currency": "PLN", "kind": "charge" },
      "availability": "available",
      "sellers": null,
      "variants": null
    }
  ],
  "item_count": 2,
  "state": "listed"
}
```


## 2. A page past the end is refused, never clamped

**HTTP request: GET {{base_url}}/catalog/elektronika?page=99**
Authorization: Bearer {{customer_token}}

**response:**
Status: 404

```json response
{ "error": "PAGE_OUT_OF_RANGE", "page": 99, "pages": 34 }
```

## 3. An unknown sort key falls back and says so

**HTTP request: GET {{base_url}}/catalog/elektronika?page=1&sort=most-liked**
Authorization: Bearer {{customer_token}}

**response:**
Status: 200

```json response
{
  "query": null,
  "total": 2000,
  "page": 1,
  "page_size": 60,
  "pages": 34,
  "sort": "relevance",
  "facets": [
    { "group": "Stan", "value": "nowe", "count": 1916 },
    { "group": "Stan", "value": "odnowione", "count": 84 }
  ],
  "applied": [],
  "items": [
    {
      "offer_number": "17215270927",
      "position": 1,
      "title": "UGREEN Hub Adapter Stacja Revodok USB-C",
      "photo": null,
      "other_options": null,
      "price": { "amount": 85670, "currency": "PLN", "kind": "charge" },
      "availability": "available",
      "sellers": null,
      "variants": null
    },
    {
      "offer_number": "15817326864",
      "position": 2,
      "title": "UGREEN Nexode Air 65W szara",
      "photo": null,
      "other_options": null,
      "price": { "amount": 97930, "currency": "PLN", "kind": "charge" },
      "availability": "available",
      "sellers": null,
      "variants": null
    }
  ],
  "item_count": 2,
  "state": "listed_default_order"
}
```


## 4. A page size override is answered, not ignored

**HTTP request: GET {{base_url}}/catalog/elektronika?page=1&page_size=120**
Authorization: Bearer {{customer_token}}

**response:**
Status: 200

```json response
{
  "query": null,
  "total": 2000,
  "page": 1,
  "page_size": 120,
  "pages": 17,
  "sort": "relevance",
  "facets": [
    { "group": "Stan", "value": "nowe", "count": 1916 },
    { "group": "Stan", "value": "odnowione", "count": 84 }
  ],
  "applied": [],
  "items": [
    {
      "offer_number": "17215270927",
      "position": 1,
      "title": "UGREEN Hub Adapter Stacja Revodok USB-C",
      "photo": null,
      "other_options": null,
      "price": { "amount": 85670, "currency": "PLN", "kind": "charge" },
      "availability": "available",
      "sellers": null,
      "variants": null
    },
    {
      "offer_number": "15817326864",
      "position": 2,
      "title": "UGREEN Nexode Air 65W szara",
      "photo": null,
      "other_options": null,
      "price": { "amount": 97930, "currency": "PLN", "kind": "charge" },
      "availability": "available",
      "sellers": null,
      "variants": null
    }
  ],
  "item_count": 2,
  "state": "listed"
}
```

## 5. A caller without the scope is refused before any read

**HTTP request: GET {{base_url}}/catalog/elektronika?page=1**

**response:**
Status: 401
