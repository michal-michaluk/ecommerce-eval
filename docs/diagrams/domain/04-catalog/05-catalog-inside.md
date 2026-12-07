# 05 — Inside catalog: five contexts, complete on one branch, empty on another

**Zoom L3 — catalog.** Five contexts cut so each owns one reason to change: `offer` (the document),
`pricing` (what it costs at instant *t*), `review` (the pivot where responsibility moves from author to shop),
`quality` (what is wrong with a draft — a calculation, no aggregate) and `reads` (every `GET`, plus the visibility
rule). Three actors work it: **ContentAuthor**, **ContentReviewer**, **Sales** — and the photographer touches only
a media component.

```mermaid
flowchart LR
  AUTHOR(["ContentAuthor"])
  REVIEWER(["ContentReviewer"])
  SALES(["Sales"])

  subgraph CAT["shop.catalog — 119 files on feat/catalog-service, 11 on this tree"]
    direction LR
    OFFER["offer<br/>Editor = Offer.Draft<br/>Definition = OfferVersion"]
    PRICING["pricing<br/>Editor = PricingModel<br/>Policy = ActivePriceCalculation"]
    REVIEW["review<br/>Process = ReviewProcess<br/>Policy = PublishDecision"]
    QUALITY["quality<br/>Policy = QualityPolicy<br/>no aggregate"]
    READS["reads<br/>OfferDraftReads · PendingReviewsReads<br/>PricingReads · OfferVisibility"]
  end

  SHOP["shopping<br/>basket · checkout"]

  AUTHOR -->|"PATCH draft<br/>PATCH media"| OFFER
  AUTHOR -->|"POST review request"| REVIEW
  REVIEWER -->|"accept / reject / withdraw"| REVIEW
  SALES -->|"set · schedule · discount"| PRICING

  OFFER -- "E: OfferDraftChanged · OfferVersionFrozen<br/>OfferRemoved" --> READS
  OFFER -- "E: OfferVersionFrozen" --> PRICING
  PRICING -- "E: PricingChanged" --> READS
  REVIEW -- "E: ReviewRequested · Accepted<br/>Rejected · Withdrawn" --> READS
  REVIEW -- "E: ReviewAccepted" --> OFFER
  REVIEW -- "P: QualityFindings" --> QUALITY
  REVIEW -- "P: OfferDraftSnapshot<br/>P: OfferPublication" --> OFFER
  OFFER -. "K: OfferPublished · ProductRemoved" .-> SHOP
  PRICING -. "K: PricesChanged" .-> SHOP
```

## Why these five cuts

| Context | Owns | The invariant that makes it a context | Evidence |
|---|---|---|---|
| `offer` | the mutable draft, the immutable frozen versions, the product's lifecycle state | one primary image, contiguous positions, availability-date shape, versions immutable | `docs/specs/catalog/17-contexts-inside.md:54` |
| `pricing` | every price and discount, current and scheduled, and a history never overwritten | stacking and currency precision live in one place (`ActivePriceCalculation`) | `docs/specs/catalog/17-contexts-inside.md:78-79` |
| `review` | the review lifecycle of a candidate — freeze, decide, trigger publication | it is the pivot: after acceptance responsibility moves from author to shop | `docs/specs/catalog/17-contexts-inside.md:76-94` |
| `quality` | what is wrong with a draft (`QP-1…QP-8` universal, `QP-10…QP-12` per category) | a calculation with configuration **only** — deliberately no aggregate | `docs/specs/catalog/17-contexts-inside.md:118` |
| `reads` | every `GET`, the denormalised rows, and the visibility rule | "is it visible today" moves with the clock, so it must be answered where the rows live | `docs/specs/catalog/17-contexts-inside.md:114-130` |

## The shape that is worth copying

`review` is upstream of `offer` for two facts and downstream of it for one — a cycle broken by **different
mechanisms**, not by a shared type:

- `review` reads a draft through the **contract port** `OfferDraftSnapshot` and commands a freeze through
  `OfferPublication`, both implemented by mediators in `offer`.
- `offer` reacts to the **event** `ReviewAccepted` to mark its own state without a second write.
- `quality` is consulted through the same `QualityFindings` port by both `review` and `offer`, and owns no
  persistence — so a rule change never touches an aggregate.

## The gap between the spec and the checked-out classpath

| What the spec says exists | This tree (`feat/browsing-delivery`) | `feat/catalog-service` |
|---|---|---|
| five packages directly under `shop.catalog`, each gated by `ArchitectureOf{Context}Test` allow-lists | `tools/` and `mediators/` plus `package-info`, `AppConfiguration`, `AppRunner` — 11 files, no domain package | 119 files: `pricing` 28, `offer` 23, `review` 21, `reads` 15, `quality` 7, `mediators` 5, `tools` 12 |
| Kafka snapshot events to shopping (`OfferPublished`, `ProductRemoved`, `PricesChanged`) | no producer anywhere; shopping has no broker dependency | topic `catalog.offer.events.v1`, `acks=all`, published inside the write transaction |
| a schema reached change-set by change-set | two changesets only: `0001-features-configuration` (table `features_configuration`) and `0002-template-placeholder` | 15 tables — `offer_document`, `offer_version`, `pricing_model`, `price_entry`, `review_process`, `offer_draft_reads`, … |
| element 12's 13 route shapes | nothing binds a route; `ArchitectureTest` still gates the context list | `POST /offers`, `PATCH /offers/{offerId}/draft`, `PATCH …/pricing`, `PATCH …/review`, `GET /reviews` |

Consequence for the running domain: the offer, price, review and quality facts a customer sees on this branch come
from the **simulated provider's documents**, not from this service — and on `feat/catalog-service` they come from
the service, which is why the two branches cannot be read as one system.

Evidence: `docs/specs/catalog/17-contexts-inside.md:16-34`, `docs/specs/catalog/12-catalog-http-api.md:5`, `services/catalog/src/main/java/shop/catalog/AppRunner.java:7`, `services/catalog/src/main/resources/db/db.changelog.yaml:3-27`, `services/shopping/build.gradle:1`, `services/shopping/src/main/resources/application.yml:91-101`.
