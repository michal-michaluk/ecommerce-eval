## 13 Gaps

Everything below is a question this document raises and the repository does not answer. Each entry names
what would close it; none of them is a recommendation to change the service.

**GAP-1 — No architecture decision record exists.** The index in chapter 12 is empty because the directory
it indexes is absent, and the decisions that shaped this build live in the three specifications' own registers
(basket D38–D73, checkout D1–D56) rather than in records of their own. Closing it means writing one record
per decision that outlives the increment — which is the point of the genre, since a register row records
what was decided and rarely what was rejected.

<!-- evidence: docs/specs/basket/log.md:108, docs/specs/basket/log.md:142, docs/specs/checkout/log.md:3 -->

**GAP-2 — The HTTP contract is not machine-readable.** The service ships no OpenAPI artifact, the
annotations declare a media type and nothing about a body, and the executable scenario this service carries
(`e2e/healthcheck.hurl`) calls the management surface only. The contracts of record are four `prove` documents —
twenty-four steps for the basket, twenty-four for the checkout and twenty-one across the browsing runner's four —
which no extractor in this repository reads. Consequences a
reader will notice: the operation chapters tabulate no response field, quote no request or response block,
and state the statuses from the advice rather than from a schema. Closing it means publishing an OpenAPI
document from the build, or teaching the pipeline the `prove` format.

<!-- evidence: services/shopping/e2e/healthcheck.hurl:1-17, services/shopping/build.gradle:76-79, docs/specs/checkout/prototypes/checkout-api.prove.md:1-7 -->

**GAP-3 — Schema objects outside the extracted model.** Three changelogs create constraints the schema
chapter cannot show: the basket's partial unique index, the checkout's unique constraint on `checkout_id`,
and the primary keys that make one checkout per basket and one last recipient per customer true. The chapter
lists tables and columns because that is what the extraction reads; the three constraints are described in
chapter 8 instead, from the changelogs themselves.

<!-- evidence: services/shopping/src/main/resources/db/changelog/0001-basket.yaml:41-47, services/shopping/src/main/resources/db/changelog/0003-checkout-process.yaml:11-27, services/shopping/src/main/resources/db/changelog/0004-last-recipient.yaml:10-19 -->

**GAP-4 — No quality of service is stated anywhere.** No material carries a latency, volume, availability
or conversion figure; both specifications say so explicitly and state their value hypotheses with the
baseline marked absent. The checkout's two timeouts are configuration, not a target. Nothing in this
document quantifies load, and nothing should be read as if it did.

<!-- evidence: docs/specs/basket/index.md:8, docs/specs/checkout/index.md:8, services/shopping/src/main/resources/application.yml:80-89 -->

**GAP-5 — The checkout's read answers a prefill its own field table does not describe.** The read resolves
the customer's last used recipient — then, failing that, the CRM — and answers it while storing nothing, so
`recipient` can be populated beside a guard that still names `recipient` as missing. Element 11's table was
amended in D56 to say so; no golden covers the prefilled body, and the contract only passes on a warm
database because the runner deletes the ordering customer's row first. Closing it needs a contract step that
reads a checkout whose store holds a recipient, which is a change to the scenario and not to this document.

<!-- evidence: services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:297-321, docs/specs/checkout/log.md:91, docs/specs/checkout/prove-of-done.md:99-104 -->

**GAP-6 — Two route summaries in the source render their path wrongly.** The Javadoc of two basket routes
embeds an inline code tag around a path that itself contains braces, so the tag closes inside the path and
the text that reaches a reader drops a brace. The defect is in the source commentary, not in the service, and
this docset therefore does not quote operation summaries at all: an operation chapter is titled by its method
and path. Closing it means escaping the braces in those two comments.

<!-- evidence: services/shopping/src/main/java/shop/shopping/basket/BasketCheckoutController.java:18, services/shopping/src/main/java/shop/shopping/basket/BasketSelectionController.java:20 -->

**GAP-7 — The catalogue is simulated, so no real provider contract is documented.** The shape a real provider
answers with — its field names, its failure modes, its pagination, its stock semantics — is pinned by the
contracts this repository carries and proved against a container it also carries, not against anybody's
catalogue. The four fault profiles make the failed reads reachable; they do not make them realistic. A real
provider that spelled a facet group otherwise than its parameter name capitalised, or that stated a partial
answer, would pass every gate here and fail the first integration.

<!-- evidence: docs/specs/basket/log.md:102, services/shopping/src/main/java/shop/shopping/offer/OfferContentRead.java:5-37, docs/specs/checkout/log.md:81 -->

**GAP-8 — No material states what makes content ineligible for a delivery method.** The policy's third input
is a `content` list per method, and both configured entries carry an empty one, so with the shipped
configuration every offered method is feasible for every content: the rule "a pickup point cannot take a
washing machine" has no data behind it. The increment leaves the decision table open by design and caps the
consequence — an exclusion is reachable only through the fixture's configured `excluded:CONTENT_NOT_ELIGIBLE`
switch. Closing it needs real size, weight or category facts from the catalogue.

<!-- evidence: docs/specs/checkout/log.md:29, services/shopping/src/main/resources/application.yml:49-55, services/shopping/src/main/java/shop/shopping/checkout/FixtureDeliveryMethodsPolicy.java:27-32 -->

**GAP-9 — The price-change notice is proven in one direction only.** The wire reports both a rise and a drop,
and the acceptance run observed only the rise: the prototype carries a rise story, and the catalogue fixture
moves a price up rather than down, so no runtime profile produces a product drop and the drop copy was never
rendered. Closing it needs a second story or a fixture lever below the handover price — both outside this
document.

<!-- evidence: docs/specs/checkout/prove-of-done.md:81, services/shopping/src/main/java/shop/shopping/browsing/ProviderFault.java:31-36, docs/specs/checkout/log.md:53 -->

**GAP-10 — The total the customer saw is reconstructed, not stored.** The confirm compares the re-priced
total against the handover's product value plus the frozen choice's price, because no column holds the number
the page rendered. A price that moved before the customer read the page is therefore refused like one that
moved after, and the recovery is the basket's next handover. Storing the read's totals would close it and
needs a column the schema does not carry.

<!-- evidence: services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:426-452 -->

**GAP-11 — The `SCOPE_shopping-service` question is closed, and the closing is configuration.** Q13 asked how
the service obtains the scope the order hop demands; D45 answers it with client credentials against the
client the realm already carries, and the adapter mints and caches the token. No document needs to reopen
it, but a deployment must state `checkout.fulfilment.client-secret` — the packaged value is a placeholder, so
a pod that states nothing answers `503 FULFILMENT_UNAVAILABLE` on every confirm.

<!-- evidence: docs/specs/checkout/log.md:32, docs/specs/checkout/log.md:73, services/shopping/src/main/resources/application.yml:80-89, services/shopping/k8s/base/deployment.yaml:121-125 -->

**GAP-12 — This context reads two catalogues, and they can disagree.** The three read routes and the checkout's
re-pricing read the provider; the basket's price, availability and shipment warehouse come from the seeded
fixture. Nothing reconciles them, so the same offer can carry one amount on its page and another in the basket,
and a shipment can be dated from a warehouse the provider does not sell from. It is a consequence of replacing
one read at a time, and the honest statement of it is that the deployment, not the code, has to keep the two
aligned until the basket's port is re-pointed at the provider.

<!-- evidence: services/shopping/src/main/java/shop/shopping/basket/BasketConfiguration.java:74-91, services/shopping/src/main/java/shop/shopping/browsing/ProviderOfferClient.java:44-50, services/shopping/src/main/java/shop/shopping/basket/ShipmentEstimates.java:112-135 -->

**GAP-13 — The calendar label's week numbering is unratified, and the provider's documents are example data.**
An answer names the projection it walked as `PL-2026w48`, which for a 2 December dispatch is one week below
ISO-8601; every golden of the calculation is consistent with that numbering and with no other, and no document
ratifies it. A consumer that knows ISO reads the same label a week earlier. The same holds for the values behind
it — the cut-offs, the transit days and the holidays are example data in the provider's documents, not a
carrier's or a warehouse's published calendar — so no number in this document is a commitment about real
logistics.

<!-- evidence: services/shopping/src/main/java/shop/shopping/delivery/DeliveryEstimate.java:41-49, docs/specs/browsing-delivery/07-delivery-estimate.md:52-58, docs/specs/browsing-delivery/09-mock-provider.md:1-16 -->
