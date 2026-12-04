## 21 Gaps

Six things a client needs that this repository cannot state. Each names what would close it.

**GAP-1 — The contract has no machine-readable form.** There is no OpenAPI document, no JSON schema and no
client artifact: the field tables in chapter 18 were read from the records the handlers answer with, the
parameter tables from the annotations, and the statuses in chapter 3 from the one advice that maps them.
Consequences: a generated client is not possible, and a change to a record is not caught by any check on the
contract. Closing it means publishing an OpenAPI document from the build, which would also make the operation
chapters generated instead of partly authored.

<!-- evidence: services/shopping/build.gradle:24-34, services/shopping/src/main/java/shop/shopping/basket/BasketContent.java:17-52, services/shopping/src/main/java/shop/shopping/checkout/CheckoutView.java:51-65 -->

**GAP-2 — No operation has a recorded request or response transcript.** The executable scenario this service
carries addresses the management surface; the contracts of record are four `prove` documents that the
documentation pipeline does not read. A client therefore sees no example body, and a response example is an
omission rather than a decision. Closing it means teaching the pipeline the scenario format, or adding a
recorded scenario in the format it already reads.

<!-- evidence: services/shopping/e2e/healthcheck.hurl:1-2, docs/specs/browsing-delivery/prototypes/catalog-api.prove.md:1-7, docs/specs/checkout/prototypes/checkout-api.prove.md:1-7 -->

**GAP-3 — Nothing states versioning, deprecation or rate limits.** No resource hierarchy carries a version
segment, no deprecation policy exists, and no rate limit is declared in any manifest or filter chain. The one
paging that does exist is the browsing listing's — `page`, `page_size` and `pages` in §18.10 — and the basket
list has no paging at all. A client that needs the rest has no answer here, and none was invented: the
specifications exclude them from scope and the deployment states none.

<!-- evidence: docs/specs/basket/index.md:150-157, docs/specs/browsing-delivery/05-result-set.md:30-35, services/shopping/src/main/java/shop/shopping/basket/BasketsController.java:31-34 -->

**GAP-4 — The provider is simulated, so its failure vocabulary is still an assumption.** The three read routes
and the estimate's configuration are answered by one mock the deployment runs itself, not by a catalogue
anybody sells from. Four fault profiles exist — `none`, `unreadable`, `unavailable`, `priceChanged` — and they
are reachable, but each is a switch an operator states and restarts for, never something a caller can provoke.
A real catalogue's failures — a partial answer, a stock count that is not a count, a taxonomy whose facet
groups are not its parameter names capitalised — remain unproven, and the last one is load-bearing: the search
route recovers a group's spelling from its parameter name and nothing else.

<!-- evidence: services/shopping/src/main/java/shop/shopping/browsing/ProviderFault.java:5-42, services/shopping/src/main/java/shop/shopping/browsing/BrowsingService.java:141-151, docs/specs/browsing-delivery/09-mock-provider.md:1-12 -->

**GAP-5 — A dead provider has a code on one read out of four.** The offer page answers `503
OFFER_READ_UNAVAILABLE`, because its offer read is the shared port and its adapter translates the provider's
failure. The two list routes, the delivery-time configuration read and every basket route do not: the failure
leaves as the browsing slice's own unchecked type, no slice type may cross into the one advice, and the client
receives the framework's `500` with no `error` code at all. The page itself is split — a failed offer read is
`503`, a failed configuration read on the same request is `500`. Closing it names one `503` code for all four
reads, in the specification rather than here.

<!-- evidence: services/shopping/src/main/java/shop/shopping/browsing/ProviderOfferClient.java:88-98, services/shopping/src/main/java/shop/shopping/browsing/ProviderUnreadable.java:8-31, services/shopping/src/main/java/shop/shopping/basket/ShipmentEstimates.java:45-51, services/shopping/src/main/java/shop/shopping/BasketErrorAdvice.java:105-124 -->

**GAP-6 — One checkout answer cannot be predicted from the request alone.** `recipient` is populated from the
customer's **last** used recipient when the checkout itself holds none, so the same `GET` on the same
`basketId` answers a different body for a returning customer than for a first-time one — and the guard can
still name `recipient` as missing beside it. The rule is stated in chapter 18 and in the specification's D56;
what a client cannot do is derive it from the request, so a client that caches a prefilled form must treat the
prefill as a default rather than a stored fact.

<!-- evidence: services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:325-345, docs/specs/checkout/log.md:92 -->
