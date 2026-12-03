## 18 Gaps

Five things a client needs that this repository cannot state. Each names what would close it.

**GAP-1 — The contract has no machine-readable form.** There is no OpenAPI document, no JSON schema and no
client artifact: the field tables in chapter 15 were read from the records the handlers answer with, and the
statuses in chapter 3 from the one advice that maps them. Consequences: a generated client is not possible,
and a change to a record is not caught by any check on the contract. Closing it means publishing an OpenAPI
document from the build, which would also make the operation chapters generated instead of partly authored.

<!-- evidence: services/shopping/build.gradle:24-34, services/shopping/src/main/java/shop/shopping/basket/BasketContent.java:42-49, services/shopping/src/main/java/shop/shopping/checkout/CheckoutView.java:51-64 -->

**GAP-2 — No operation has a recorded request or response transcript.** The executable scenario this service
carries addresses the management surface; the contracts of record are two `prove` documents that the
documentation pipeline does not read. A client therefore sees no example body, and a response example is an
omission rather than a decision. Closing it means teaching the pipeline the scenario format, or adding a
recorded scenario in the format it already reads.

<!-- evidence: services/shopping/e2e/healthcheck.hurl:1-2, docs/specs/checkout/prototypes/checkout-api.prove.md:1-7 -->

**GAP-3 — Nothing states versioning, deprecation, pagination or rate limits.** Neither resource hierarchy
carries a version segment, no deprecation policy exists, the one list route returns an envelope with no
`page`/`size`, and no rate limit is declared in any manifest or filter chain. A client that needs any of
these has no answer here, and none was invented: both specifications exclude them from scope and the
deployment states none.

<!-- evidence: docs/specs/basket/index.md:150-157, services/shopping/src/main/java/shop/shopping/basket/BasketsController.java:31-34 -->

**GAP-4 — The offer read is a fixture on both sides, so its failure vocabulary is an assumption.** The `503`
status and the `stale` line exist because a read can fail. What a real provider's failure looks like — a
timeout, a partial answer, a stock count that is not a count — is written into the basket's element 08 and
the checkout's element 14 from golden assumptions that the browsing slice has not yet confirmed. A client
that branches on `503` is branching on this service's promise, which is correct; a client that expects the
provider's own codes is not.

<!-- evidence: docs/specs/basket/log.md:102, services/shopping/docs/offer-fixture.md:99-101, services/shopping/src/main/java/shop/shopping/checkout/OfferSnapshotRead.java:7-10 -->

**GAP-5 — One checkout answer cannot be predicted from the request alone.** `recipient` is populated from the
customer's **last** used recipient when the checkout itself holds none, so the same `GET` on the same
`basketId` answers a different body for a returning customer than for a first-time one — and the guard can
still name `recipient` as missing beside it. The rule is stated in chapter 15 and in the specification's D56;
what a client cannot do is derive it from the request, so a client that caches a prefilled form must treat
the prefill as a default rather than a stored fact.

<!-- evidence: services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:292-320, docs/specs/checkout/log.md:92 -->
