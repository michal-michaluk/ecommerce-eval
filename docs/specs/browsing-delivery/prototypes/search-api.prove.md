# Search API — the query answer (element 11)

The query route element 02 renders. Same `ResultSet` shape as element 10 — the difference is the query
and the facet column, not the object.

**vars:**
- base_url: http://127.0.0.1:8082
- customer_token: override-with---var-customer_token

## 1. A query answers with its count surfaced

**HTTP request: GET {{base_url}}/search?q=iPhone+charger&page=1&sort=relevance**
Authorization: Bearer {{customer_token}}

**response:**
Status: 200

```json response
{
  "query": "iPhone charger",
  "total": 2000,
  "page": 1,
  "pages": 34,
  "sort": "relevance",
  "state": "listed",
  "applied": []
}
```


## 2. A facet narrows the set and carries its own count

**HTTP request: GET {{base_url}}/search?q=iPhone+charger&stan=nowe&page=1**
Authorization: Bearer {{customer_token}}

**response:**
Status: 200

```json response
{ "query": "iPhone charger", "total": 1916, "pages": 32, "page_size": 60, "state": "listed", "applied": [ { "group": "Stan", "value": "nowe" } ] }
```


## 3. A combination with no results is an error under that URL, not an empty list

**HTTP request: GET {{base_url}}/search?q=iPhone+charger&stan=używane&page=1**
Authorization: Bearer {{customer_token}}

**response:**
Status: 404

```json response
{ "error": "NO_RESULTS", "applied": [ { "group": "Stan", "value": "używane" } ] }
```

## 4. A query with no text is refused

**HTTP request: GET {{base_url}}/search?q=&page=1**
Authorization: Bearer {{customer_token}}

**response:**
Status: 422

```json response
{ "error": "QUERY_REQUIRED" }
```
