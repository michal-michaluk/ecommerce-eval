# catalog — the element-12 HTTP contract (four resource shapes, one edit endpoint per family)

The requests of the element-12 prototype contract, in the same order, with the status every one of them
must answer. Run it through the repo runner:

```bash
./run-prove.sh catalog      # from eval/ecommerce; runs this scenario twice, back to back
prove validate docs/specs/catalog/prototypes/catalog-http-api.prove.md   # offline, no cluster
```

### STATUS: NOT EXECUTABLE ON THIS DEPLOYMENT — measured, not assumed

The deployed `catalog` on branch `feat/basket` carries **no element-12 surface**. Measured against the
cluster:

```text
GET  http://127.0.0.1:8080/offers?page=0&size=20   (author token) → 404
POST http://127.0.0.1:8080/offers                  (author token) → 404
{"timestamp":"…","status":404,"error":"Not Found","path":"/offers"}
```

`services/catalog/src/main/java/shop/catalog/` on this branch has no `offer/`, `pricing/`, `review/` or
`reads/` package; the implementation lives on `feat/catalog-domain-model`. So this scenario stops at
step 2 on every run, `404` where the contract says `201`, and that is the *only* class of failure it
reports: the service does not answer its own suite.

### What the goldens here are, and what they are not

Every request below is the prototype's own request — method, path, headers, body — unchanged, and every
status is the contract's. The goldens are **derived from the implementation on
`feat/catalog-domain-model`** (the response records `OfferController.OfferView`, `OffersPage.Paging`,
`OfferDraftController.DraftView`, `PricingController.Pricing`, `ReviewController.ServedReview`,
`OfferVersionsController.RevertedVersion`/`VersionsPage`, `ApiErrorAdvice.Refusal`/`Rejected`) — they were
**never observed against a running service**, because there is none to observe. Where a sub-document is a
domain value of another element whose wire shape the implementation does not pin (`description.identifiers`,
`description.parameters`, `description.blocks`, `quality.findings`, `candidate`, discount entries), the step
says so and excludes it with `ignore:` rather than inventing it: an excluded field is visible in the file,
a guessed field would not be.

### Identifiers and dates

Every generated value is captured where it arrives and referenced afterwards: `offer_id` and
`review_id` from the answers that mint them, `scheduled_price_id`/`started_price_id` from the pricing read
(the prototype named both without ever capturing them), and the three fixture offers the error paths need —
`offer_without_media`, `offer_with_findings`, `offer_without_review` — are created in-protocol instead of
being assumed to exist. No date is hardcoded: `availability_future` is derived by the runner and the price
ranges travel as variables, because element 12 D35 forbids a fixed date in the contract.

**vars:**
- base_url: http://127.0.0.1:8080
- author_token: override-with---var-author_token
- reviewer_token: override-with---var-reviewer_token
- photographer_token: override-with---var-photographer_token
- sales_token: override-with---var-sales_token
- availability_future: 2026-06-01
- price_from_future: 2026-06-01T00:00:00Z
- price_until_future: 2026-07-01T00:00:00Z

## 1. Unauthenticated is refused — 401, no body

**HTTP request: GET {{base_url}}/offers?page=0&size=20**

**response:**
Status: 401

## 2. ContentAuthor creates the offer — 201, born a draft with no version

**HTTP request: POST {{base_url}}/offers**
Authorization: Bearer {{author_token}}
Content-Type: application/json

```json request
{
  "title": "LEGO Star Wars SMART Play X-Wing Czerwona Piątka Luke'a 75423",
  "productNumber": "75423",
  "eanGtin": "5702017817705",
  "categoryPath": ["Dziecko", "Zabawki", "Klocki", "LEGO", "Zestawy", "Star Wars"]
}
```

**response:**
Status: 201

```json response
{
  "offerId": "OFR-00000000",
  "offerState": "draft",
  "offerVersion": null,
  "availabilityStart": null
}
```

**capture offer_id:** $.offerId
**ignore:**
- $.offerId

## 3. Author edits the description draft — one PATCH for every content component

`description.identifiers`, `.parameters` and `.blocks` are element 01's own carriers: the implementation
does not pin their wire shape for the draft view, so they are excluded instead of guessed. `quality`
carries element 08's findings and is reported on by the policy, not by this contract.

**HTTP request: PATCH {{base_url}}/offers/{{offer_id}}/draft**
Authorization: Bearer {{author_token}}
Content-Type: application/json

```json request
{
  "description": {
    "parameters": [
      { "code": "childAge",     "label": "Wiek dziecka",     "value": "6+", "valueType": "rangeFrom", "from": 6, "unit": "lat" },
      { "code": "pieceCount",   "label": "Liczba elementów", "value": 581,  "valueType": "integer" },
      { "code": "gender",       "label": "Płeć",             "value": ["boys", "girls", "unisex"], "valueType": "enumSet" },
      { "code": "certificates", "label": "Certyfikaty, opinie, atesty", "value": ["CE", "EN 71"], "valueType": "list" },
      { "code": "safetyInfo",   "label": "Informacje dot. bezpieczeństwa i zgodności produktu",
        "value": "Nie nadaje się dla dzieci w wieku poniżej 36 miesięcy", "valueType": "text" },
      { "code": "condition",    "label": "Stan",             "value": "Nowy", "valueType": "text" }
    ],
    "blocks": [
      { "type": "paragraph", "text": "Odkryj nową galaktykę LEGO Star Wars dzięki interaktywnej zabawce konstrukcyjnej X-Wing Czerwona Piątka Luke'a (75423)." },
      { "type": "bulletList", "items": ["Interaktywna zabawka konstrukcyjna", "SMART klocek", "Model emituje dźwięki i światła"] }
    ]
  }
}
```

**response:**
Status: 200

```json response
{
  "offerId": "{{offer_id}}",
  "offerState": "draft",
  "availabilityStart": null,
  "description": {
    "title": "LEGO Star Wars SMART Play X-Wing Czerwona Piątka Luke'a 75423"
  },
  "media": [],
  "quality": {
    "findings": []
  }
}
```

**ignore:**
- $.description.identifiers
- $.description.brand
- $.description.condition
- $.description.categoryPath
- $.description.parameters
- $.description.blocks
- $.quality

## 4. Photographer adds media through the same draft PATCH — media only (D13a)

**HTTP request: PATCH {{base_url}}/offers/{{offer_id}}/draft**
Authorization: Bearer {{photographer_token}}
Content-Type: application/json

```json request
{
  "media": {
    "add": [
      { "kind": "image", "format": "jpg", "position": 1, "primary": true,  "url": "https://cdn.example/M-01.jpg" },
      { "kind": "image", "format": "jpg", "position": 2, "primary": false, "url": "https://cdn.example/M-02.jpg" },
      { "kind": "video", "format": "mp4", "position": 3, "primary": false, "url": "https://cdn.example/M-03.mp4", "durationSec": 18 }
    ]
  }
}
```

**response:**
Status: 200

```json response
{
  "offerId": "{{offer_id}}",
  "offerState": "draft",
  "availabilityStart": null,
  "description": {
    "title": "LEGO Star Wars SMART Play X-Wing Czerwona Piątka Luke'a 75423"
  },
  "media": [
    {
      "kind": "image",
      "format": "jpg",
      "position": 1,
      "primary": true,
      "url": "https://cdn.example/M-01.jpg",
      "durationSec": null
    },
    {
      "kind": "image",
      "format": "jpg",
      "position": 2,
      "primary": false,
      "url": "https://cdn.example/M-02.jpg",
      "durationSec": null
    },
    {
      "kind": "video",
      "format": "mp4",
      "position": 3,
      "primary": false,
      "url": "https://cdn.example/M-03.mp4",
      "durationSec": null
    }
  ],
  "quality": {
    "findings": []
  }
}
```

**ignore:**
- $.media[*].mediaId
- $.description.identifiers
- $.description.brand
- $.description.condition
- $.description.categoryPath
- $.description.parameters
- $.description.blocks
- $.quality

## 5. Author sets the availability start — a derived date, never a written one (D35)

**HTTP request: PATCH {{base_url}}/offers/{{offer_id}}/draft**
Authorization: Bearer {{author_token}}
Content-Type: application/json

```json request
{ "availabilityStart": "{{availability_future}}" }
```

**response:**
Status: 200

```json response
{
  "offerId": "{{offer_id}}",
  "offerState": "draft",
  "availabilityStart": "{{availability_future}}",
  "description": {
    "title": "LEGO Star Wars SMART Play X-Wing Czerwona Piątka Luke'a 75423"
  },
  "media": [],
  "quality": {
    "findings": []
  }
}
```

**ignore:**
- $.media
- $.description.identifiers
- $.description.brand
- $.description.condition
- $.description.categoryPath
- $.description.parameters
- $.description.blocks
- $.quality

## 6. Read the draft — description, media, availability and the findings as they stand

**HTTP request: GET {{base_url}}/offers/{{offer_id}}/draft**
Authorization: Bearer {{author_token}}

**response:**
Status: 200

```json response
{
  "offerId": "{{offer_id}}",
  "offerState": "draft",
  "availabilityStart": "{{availability_future}}",
  "description": {
    "title": "LEGO Star Wars SMART Play X-Wing Czerwona Piątka Luke'a 75423"
  },
  "media": [],
  "quality": {
    "findings": []
  }
}
```

**ignore:**
- $.media
- $.description.identifiers
- $.description.brand
- $.description.condition
- $.description.categoryPath
- $.description.parameters
- $.description.blocks
- $.quality

## 7. Sales sets the current price and a discount — one PATCH

**HTTP request: PATCH {{base_url}}/offers/{{offer_id}}/pricing**
Authorization: Bearer {{sales_token}}
Content-Type: application/json

```json request
{
  "prices": [ { "currency": "PLN", "amountMinor": 30989 } ],
  "discounts": [ { "kind": "percentage", "basisPoints": 1000, "validFrom": "{{price_from_future}}", "validUntil": "{{price_until_future}}" } ]
}
```

**response:**
Status: 200

```json response
{
  "current": {
    "priceId": "PRC-00000000",
    "amountMinor": 30989,
    "currency": "PLN",
    "validFrom": "{{price_from_future}}",
    "validUntil": null
  },
  "scheduled": [],
  "history": [],
  "discounts": {
    "active": [],
    "scheduled": [],
    "expired": []
  }
}
```

**capture started_price_id:** $.current.priceId
**ignore:**
- $.current.priceId
- $.current.validFrom
- $.discounts

## 8. Sales schedules a future price through the same PATCH

**HTTP request: PATCH {{base_url}}/offers/{{offer_id}}/pricing**
Authorization: Bearer {{sales_token}}
Content-Type: application/json

```json request
{ "prices": [ { "currency": "PLN", "amountMinor": 29900, "validFrom": "{{price_from_future}}" } ] }
```

**response:**
Status: 200

```json response
{
  "current": {
    "priceId": "PRC-00000000",
    "amountMinor": 30989,
    "currency": "PLN",
    "validFrom": "2026-11-19T00:00:00Z",
    "validUntil": null
  },
  "scheduled": [
    {
      "priceId": "PRC-00000001",
      "amountMinor": 29900,
      "currency": "PLN",
      "validFrom": "{{price_from_future}}",
      "validUntil": null
    }
  ],
  "history": [],
  "discounts": {
    "active": [],
    "scheduled": [],
    "expired": []
  }
}
```

**capture scheduled_price_id:** $.scheduled[0].priceId
**ignore:**
- $.current.priceId
- $.current.validFrom
- $.scheduled[*].priceId
- $.discounts

## 9. Read pricing — current, scheduled, history and the discounts

**HTTP request: GET {{base_url}}/offers/{{offer_id}}/pricing**
Authorization: Bearer {{sales_token}}

**response:**
Status: 200

```json response
{
  "current": {
    "priceId": "{{started_price_id}}",
    "amountMinor": 30989,
    "currency": "PLN",
    "validFrom": "2026-11-19T00:00:00Z",
    "validUntil": null
  },
  "scheduled": [
    {
      "priceId": "{{scheduled_price_id}}",
      "amountMinor": 29900,
      "currency": "PLN",
      "validFrom": "{{price_from_future}}",
      "validUntil": null
    }
  ],
  "history": [],
  "discounts": {
    "active": [],
    "scheduled": [],
    "expired": []
  }
}
```

**ignore:**
- $.current.validFrom
- $.discounts

## 10. Remove a scheduled entry through the same PATCH

**HTTP request: PATCH {{base_url}}/offers/{{offer_id}}/pricing**
Authorization: Bearer {{sales_token}}
Content-Type: application/json

```json request
{ "removePriceIds": ["{{scheduled_price_id}}"] }
```

**response:**
Status: 200

```json response
{
  "current": {
    "priceId": "{{started_price_id}}",
    "amountMinor": 30989,
    "currency": "PLN",
    "validFrom": "2026-11-19T00:00:00Z",
    "validUntil": null
  },
  "scheduled": [],
  "history": [],
  "discounts": {
    "active": [],
    "scheduled": [],
    "expired": []
  }
}
```

**ignore:**
- $.current.validFrom
- $.discounts

## 11. Author starts the review — POST starts, and the candidate is frozen

**HTTP request: POST {{base_url}}/offers/{{offer_id}}/review**
Authorization: Bearer {{author_token}}
Content-Type: application/json

```json request
{}
```

**response:**
Status: 201

```json response
{
  "reviewId": "RVV-00000000",
  "offerId": "{{offer_id}}",
  "state": "requested",
  "requestedBy": "the-author",
  "requestedAt": "2026-11-19T00:00:00Z",
  "reviewedBy": null,
  "reviewedAt": null,
  "reason": null,
  "publishedOfferVersion": null,
  "candidate": {
    "description": null,
    "media": [],
    "availabilityStart": "{{availability_future}}"
  },
  "findings": [],
  "override": null
}
```

**capture review_id:** $.reviewId
**capture author_identity:** $.requestedBy
**ignore:**
- $.reviewId
- $.requestedBy
- $.requestedAt
- $.candidate.description
- $.candidate.media
- $.findings

## 12. Reviewer reads the pending list — paged, and the run's review is on it

The list is shared by every review ever requested, so the run's row is matched as a subsequence: it must
be there with these values, wherever the older rows sit.

**HTTP request: GET {{base_url}}/reviews?page=0&size=20**
Authorization: Bearer {{reviewer_token}}

**response:**
Status: 200

```json response
{
  "items": [
    {
      "reviewId": "{{review_id}}",
      "offerId": "{{offer_id}}",
      "title": "LEGO Star Wars SMART Play X-Wing Czerwona Piątka Luke'a 75423",
      "requestedBy": "{{author_identity}}",
      "requestedAt": "2026-11-19T00:00:00Z",
      "waitingFor": "a moment",
      "findingsCount": 0
    }
  ],
  "page": {
    "number": 0,
    "size": 20,
    "totalElements": 1,
    "totalPages": 1
  }
}
```

**ignore:**
- $.items[*].waitingFor
- $.items[*].requestedAt
- $.page.totalElements
- $.page.totalPages
**ignore others:**
- $.items

## 13. Reviewer reads the review — the frozen candidate and its findings

**HTTP request: GET {{base_url}}/offers/{{offer_id}}/review**
Authorization: Bearer {{reviewer_token}}

**response:**
Status: 200

```json response
{
  "reviewId": "{{review_id}}",
  "offerId": "{{offer_id}}",
  "state": "requested",
  "requestedBy": "{{author_identity}}",
  "requestedAt": "2026-11-19T00:00:00Z",
  "reviewedBy": null,
  "reviewedAt": null,
  "reason": null,
  "publishedOfferVersion": null,
  "candidate": {
    "description": null,
    "media": [],
    "availabilityStart": "{{availability_future}}"
  },
  "findings": [],
  "override": null
}
```

**ignore:**
- $.requestedAt
- $.candidate.description
- $.candidate.media
- $.findings

## 14. Reviewer accepts — the edit publishes (D15)

**HTTP request: PATCH {{base_url}}/offers/{{offer_id}}/review**
Authorization: Bearer {{reviewer_token}}
Content-Type: application/json

```json request
{ "decision": "accepted" }
```

**response:**
Status: 200

```json response
{
  "reviewId": "{{review_id}}",
  "offerId": "{{offer_id}}",
  "state": "accepted",
  "requestedBy": "{{author_identity}}",
  "requestedAt": "2026-11-19T00:00:00Z",
  "reviewedBy": "the-reviewer",
  "reviewedAt": "2026-11-19T00:00:00Z",
  "reason": null,
  "publishedOfferVersion": 1,
  "candidate": {
    "description": null,
    "media": [],
    "availabilityStart": "{{availability_future}}"
  },
  "findings": [],
  "override": null
}
```

**capture reviewer_identity:** $.reviewedBy
**ignore:**
- $.reviewedBy
- $.requestedAt
- $.reviewedAt
- $.candidate.description
- $.candidate.media
- $.findings

## 15. The offer the publication produced — published, version 1, not yet visible

**HTTP request: GET {{base_url}}/offers/{{offer_id}}**
Authorization: Bearer {{author_token}}

**response:**
Status: 200

```json response
{
  "offerId": "{{offer_id}}",
  "offerState": "published",
  "offerVersion": 1,
  "availabilityStart": "{{availability_future}}"
}
```

## 16. Replaying the same decision is a no-op, not a second version

**HTTP request: PATCH {{base_url}}/offers/{{offer_id}}/review**
Authorization: Bearer {{reviewer_token}}
Content-Type: application/json

```json request
{ "decision": "accepted" }
```

**response:**
Status: 200

```json response
{
  "reviewId": "{{review_id}}",
  "offerId": "{{offer_id}}",
  "state": "accepted",
  "requestedBy": "{{author_identity}}",
  "requestedAt": "2026-11-19T00:00:00Z",
  "reviewedBy": "{{reviewer_identity}}",
  "reviewedAt": "2026-11-19T00:00:00Z",
  "reason": null,
  "publishedOfferVersion": 1,
  "candidate": {
    "description": null,
    "media": [],
    "availabilityStart": "{{availability_future}}"
  },
  "findings": [],
  "override": null
}
```

**ignore:**
- $.requestedAt
- $.reviewedAt
- $.candidate.description
- $.candidate.media
- $.findings

## 17. Revert creates a new published version — POST creates (D19)

**HTTP request: POST {{base_url}}/offers/{{offer_id}}/versions**
Authorization: Bearer {{reviewer_token}}
Content-Type: application/json

```json request
{ "copyFrom": 1 }
```

**response:**
Status: 201

```json response
{
  "offerId": "{{offer_id}}",
  "offerState": "published",
  "offerVersion": 2,
  "copiedFrom": 1
}
```

## 18. Removal is an edit of the offer state, not of the draft

**HTTP request: PATCH {{base_url}}/offers/{{offer_id}}**
Authorization: Bearer {{reviewer_token}}
Content-Type: application/json

```json request
{ "offerState": "removed" }
```

**response:**
Status: 200

```json response
{
  "offerId": "{{offer_id}}",
  "offerState": "removed",
  "offerVersion": 2,
  "availabilityStart": "{{availability_future}}"
}
```

## 19. No token on a write — 401 before the command is read

**HTTP request: POST {{base_url}}/offers**
Content-Type: application/json

```json request
{ "title": "x" }
```

**response:**
Status: 401

## 20. An author may not decide a review — 403 from the framework, empty body

**HTTP request: PATCH {{base_url}}/offers/{{offer_id}}/review**
Authorization: Bearer {{author_token}}
Content-Type: application/json

```json request
{ "decision": "accepted" }
```

**response:**
Status: 403

## 21. Field-level scope — a photographer may not edit the description

**HTTP request: PATCH {{base_url}}/offers/{{offer_id}}/draft**
Authorization: Bearer {{photographer_token}}
Content-Type: application/json

```json request
{ "description": { "title": "x" } }
```

**response:**
Status: 403

```json response
{
  "reason": "FIELD_NOT_IN_SCOPE",
  "findings": []
}
```

## 22. Field-level scope — an author may not touch media

**HTTP request: PATCH {{base_url}}/offers/{{offer_id}}/draft**
Authorization: Bearer {{author_token}}
Content-Type: application/json

```json request
{ "media": { "add": [ { "kind": "image", "format": "jpg", "position": 4, "primary": false, "url": "https://cdn.example/M-04.jpg" } ] } }
```

**response:**
Status: 403

```json response
{
  "reason": "FIELD_NOT_IN_SCOPE",
  "findings": []
}
```

## 23. Sales may not edit the draft — 403

**HTTP request: PATCH {{base_url}}/offers/{{offer_id}}/draft**
Authorization: Bearer {{sales_token}}
Content-Type: application/json

```json request
{ "availabilityStart": "2026-08-01" }
```

**response:**
Status: 403

```json response
{
  "reason": "FIELD_NOT_IN_SCOPE",
  "findings": []
}
```

## 24. An invalid GTIN check digit is a broken command — 400 naming the field

**HTTP request: POST {{base_url}}/offers**
Authorization: Bearer {{author_token}}
Content-Type: application/json

```json request
{ "title": "LEGO", "productNumber": "1", "eanGtin": "5702017817706", "categoryPath": ["Dziecko"] }
```

**response:**
Status: 400

```json response
{
  "errors": [
    {
      "field": "eanGtin"
    }
  ]
}
```

## 25. A draft PATCH with an unknown component — 400 naming it

**HTTP request: PATCH {{base_url}}/offers/{{offer_id}}/draft**
Authorization: Bearer {{author_token}}
Content-Type: application/json

```json request
{ "titlee": "typo" }
```

**response:**
Status: 400

```json response
{
  "errors": [
    {
      "field": "titlee"
    }
  ]
}
```

## 26. A collection without its paging parameter — 400 naming the parameter

**HTTP request: GET {{base_url}}/reviews**
Authorization: Bearer {{reviewer_token}}

**response:**
Status: 400

```json response
{
  "errors": [
    {
      "field": "page"
    }
  ]
}
```

## 27. An unknown offer is a 404 with no body

**HTTP request: GET {{base_url}}/offers/OFR-000000**
Authorization: Bearer {{author_token}}

**response:**
Status: 404

## 28. A review cannot start without a primary image — 409 (02 RULE-1)

The offer is created here: the prototype named `{{offer_without_media}}` as a fixture nothing in the file
produced.

**HTTP request: POST {{base_url}}/offers**
Authorization: Bearer {{author_token}}
Content-Type: application/json

```json request
{
  "title": "LEGO Technic Ferrari SF-24 F1",
  "productNumber": "42207",
  "eanGtin": "5702017817705",
  "categoryPath": ["Dziecko", "Zabawki", "Klocki", "LEGO", "Technic"]
}
```

**response:**
Status: 201

```json response
{
  "offerId": "OFR-00000001",
  "offerState": "draft",
  "offerVersion": null,
  "availabilityStart": null
}
```

**capture no_media_offer:** $.offerId
**ignore:**
- $.offerId

## 29. The review of the media-less offer is refused — 409 MEDIA_PRIMARY_REQUIRED

**HTTP request: POST {{base_url}}/offers/{{no_media_offer}}/review**
Authorization: Bearer {{author_token}}
Content-Type: application/json

```json request
{}
```

**response:**
Status: 409

```json response
{
  "reason": "MEDIA_PRIMARY_REQUIRED",
  "findings": []
}
```

**ignore:**
- $.findings

## 30. An offer whose draft raises blocking findings — the fixture the error path needs

The prototype named `{{offer_with_findings}}`: created here, drafted here, and its review started here,
so that a decision over it has something to refuse.

**HTTP request: POST {{base_url}}/offers**
Authorization: Bearer {{author_token}}
Content-Type: application/json

```json request
{
  "title": "LEGO Icons Orchidea",
  "productNumber": "10311",
  "eanGtin": "5702017817705",
  "categoryPath": ["Dziecko", "Zabawki", "Klocki", "LEGO", "Icons"]
}
```

**response:**
Status: 201

```json response
{
  "offerId": "OFR-00000002",
  "offerState": "draft",
  "offerVersion": null,
  "availabilityStart": null
}
```

**capture findings_offer:** $.offerId
**ignore:**
- $.offerId

## 31. Media and a start date, so the review can be requested at all

**HTTP request: PATCH {{base_url}}/offers/{{findings_offer}}/draft**
Authorization: Bearer {{photographer_token}}
Content-Type: application/json

```json request
{
  "media": {
    "add": [ { "kind": "image", "format": "jpg", "position": 1, "primary": true, "url": "https://cdn.example/M-11.jpg" } ]
  },
  "availabilityStart": "{{availability_future}}"
}
```

**response:**
Status: 200

```json response
{
  "offerId": "{{findings_offer}}",
  "offerState": "draft",
  "availabilityStart": "{{availability_future}}",
  "description": {
    "title": "LEGO Icons Orchidea"
  },
  "media": [],
  "quality": {
    "findings": []
  }
}
```

**ignore:**
- $.media
- $.description.identifiers
- $.description.brand
- $.description.condition
- $.description.categoryPath
- $.description.parameters
- $.description.blocks
- $.quality

## 32. The review of the findings offer is started

**HTTP request: POST {{base_url}}/offers/{{findings_offer}}/review**
Authorization: Bearer {{author_token}}
Content-Type: application/json

```json request
{}
```

**response:**
Status: 201

```json response
{
  "reviewId": "RVV-00000001",
  "offerId": "{{findings_offer}}",
  "state": "requested",
  "requestedBy": "{{author_identity}}",
  "requestedAt": "2026-11-19T00:00:00Z",
  "reviewedBy": null,
  "reviewedAt": null,
  "reason": null,
  "publishedOfferVersion": null,
  "candidate": {
    "description": null,
    "media": [],
    "availabilityStart": "{{availability_future}}"
  },
  "findings": [],
  "override": null
}
```

**capture findings_review_id:** $.reviewId
**ignore:**
- $.reviewId
- $.requestedBy
- $.requestedAt
- $.candidate.description
- $.candidate.media
- $.findings

## 33. Acceptance is blocked by the blocking findings — 409 QUALITY_FINDINGS (09 R2)

**HTTP request: PATCH {{base_url}}/offers/{{findings_offer}}/review**
Authorization: Bearer {{reviewer_token}}
Content-Type: application/json

```json request
{ "decision": "accepted" }
```

**response:**
Status: 409

```json response
{
  "reason": "QUALITY_FINDINGS",
  "findings": []
}
```

**ignore:**
- $.findings

## 34. The author pushes a review past the gate with an explicit override (04 RULE-8)

The prototype's own sequence: the refusal above leaves the author the escape of starting the review again
with the findings they take responsibility for, so this request asserts the `201` the contract gives it and
the override it records — the actor is the caller (captured), the instant is the service's.

**HTTP request: POST {{base_url}}/offers/{{findings_offer}}/review**
Authorization: Bearer {{author_token}}
Content-Type: application/json

```json request
{ "override": { "findings": ["QP-6"] } }
```

**response:**
Status: 201

```json response
{
  "reviewId": "RVV-00000002",
  "offerId": "{{findings_offer}}",
  "state": "requested",
  "requestedBy": "{{author_identity}}",
  "requestedAt": "2026-11-19T00:00:00Z",
  "reviewedBy": null,
  "reviewedAt": null,
  "reason": null,
  "publishedOfferVersion": null,
  "candidate": {
    "description": null,
    "media": [],
    "availabilityStart": "{{availability_future}}"
  },
  "findings": [],
  "override": {
    "actor": "{{author_identity}}",
    "recordedAt": "2026-11-19T00:00:00Z",
    "findings": [
      "QP-6"
    ]
  }
}
```

**capture override_review_id:** $.reviewId
**ignore:**
- $.reviewId
- $.requestedAt
- $.override.recordedAt
- $.candidate.description
- $.candidate.media
- $.findings

## 35. An offer with no review at all — the fixture the last error path needs

**HTTP request: POST {{base_url}}/offers**
Authorization: Bearer {{author_token}}
Content-Type: application/json

```json request
{
  "title": "LEGO Botanicals Bukiet Róż",
  "productNumber": "10328",
  "eanGtin": "5702017817705",
  "categoryPath": ["Dziecko", "Zabawki", "Klocki", "LEGO", "Botanicals"]
}
```

**response:**
Status: 201

```json response
{
  "offerId": "OFR-00000003",
  "offerState": "draft",
  "offerVersion": null,
  "availabilityStart": null
}
```

**capture no_review_offer:** $.offerId
**ignore:**
- $.offerId

## 36. No open review to decide — 409 REVIEW_NOT_OPEN

**HTTP request: PATCH {{base_url}}/offers/{{no_review_offer}}/review**
Authorization: Bearer {{reviewer_token}}
Content-Type: application/json

```json request
{ "decision": "rejected", "reason": "brak opisu" }
```

**response:**
Status: 409

```json response
{
  "reason": "REVIEW_NOT_OPEN",
  "findings": []
}
```

**ignore:**
- $.findings

## 37. A started price entry cannot be removed, only closed by a new one — 409 (03 RULE-8)

**HTTP request: PATCH {{base_url}}/offers/{{offer_id}}/pricing**
Authorization: Bearer {{sales_token}}
Content-Type: application/json

```json request
{ "removePriceIds": ["{{started_price_id}}"] }
```

**response:**
Status: 409

```json response
{
  "reason": "PRICE_ALREADY_STARTED",
  "findings": []
}
```

**ignore:**
- $.findings

## 38. A second open review for the same offer — 409 (04 RULE-1)

The review of the findings offer (step 32) is still open, so this is the second start.

**HTTP request: POST {{base_url}}/offers/{{findings_offer}}/review**
Authorization: Bearer {{author_token}}
Content-Type: application/json

```json request
{}
```

**response:**
Status: 409

```json response
{
  "reason": "REVIEW_ALREADY_OPEN",
  "findings": []
}
```

**ignore:**
- $.findings

## 39. A removed offer cannot be edited, draft included — 409 OFFER_REMOVED

**HTTP request: PATCH {{base_url}}/offers/{{offer_id}}/draft**
Authorization: Bearer {{author_token}}
Content-Type: application/json

```json request
{ "availabilityStart": "2026-08-01" }
```

**response:**
Status: 409

```json response
{
  "reason": "OFFER_REMOVED",
  "findings": []
}
```

**ignore:**
- $.findings
