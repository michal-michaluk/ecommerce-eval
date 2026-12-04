# browsing-delivery — Implementation Plan

Session: `2026-12-03T20:11Z` · spec `docs/specs/browsing-delivery/` on `main` (PR #183 merged 20:06Z) · plan ticket [#184](https://github.com/michal-michaluk/ecommerce-eval/issues/184)

## Tickets

- Spec ticket: [#167 browsing and delivery estimate — specification session](https://github.com/michal-michaluk/ecommerce-eval/issues/167) (closed **done**)
- Plan ticket: [#184 browsing and delivery estimate — implementation plan](https://github.com/michal-michaluk/ecommerce-eval/issues/184)
- Element issues: #168–#182 (children of #167)
- Impl: sub-tasks #185–#205 (21 nodes: 19 planned + `offer-product-number` and `review-fixes`, both forced during execution), report [#206](https://github.com/michal-michaluk/ecommerce-eval/issues/206), branch `feat/browsing-delivery` (62 commits), PR opened from it

## Baseline

- **Branch:** implementation branches `feat/browsing-delivery` off `main` (carries the spec, PR #183 merged). Worktree clean at plan start.
- **Scope authority:** `docs/specs/browsing-delivery/spec.md` — D1–D29 bind the implementation, elements `01`–`15` are landed verbatim, `plan.md` is this file. The register lives in `spec.md` (§Decisions, §Open questions, §Spec Corrections Applied during Plan); there is no `index.md` and no `log.md` in this folder, by the spec's own stated deviation.
- **Corrections this session landed:** C1–C8 (see `spec.md` §Spec Corrections Applied during Plan) — `item_count`, the configuration's `default_lane`/`default_delivery_zone`, seeded `{DPD, smart}`, the provider's two result-set routes + `stock{units}`, its runtime and owner, the `confirm_at` probe on offer and basket reads, and the refused implicit basket creation. All nine prove documents still validate; DoD1–DoD6 hold at 21/21/15/20 cases and 5/4/4/**8** steps.
- **No frontend:** elements 01–03 ship as the landed Storybook prototype (9 stories, 4 flows) plus the wire goldens (checkout D41 pattern). DoD7 is re-run as a gate, no view is implemented.
- **Absorbed:** open issue [#157](https://github.com/michal-michaluk/ecommerce-eval/issues/157) (`refactor wave 2`) is done by element 13's nodes (D29).

## Implementation Plan

### Available Infrastructure

- **Build:** Gradle wrapper 9.5.1 in `services/shopping`, Java 25 toolchain, Spring Boot 4.1.0; `./gradlew build` also runs SpotBugs+findsecbugs, ArchUnit 1.4.2 and JaCoCo `jacocoTestCoverageVerification` at **80 % INSTRUCTION** (`check.dependsOn`).
- **Test:** JUnit 5 + AssertJ, MockMvc, Testcontainers (PostgreSQL + Keycloak), ArchUnit. `test` excludes `**/e2e/**`; `k8s/base/configmap.yaml` is a declared test input (`OfferSeedDocumentTest`).
- **Lint / static:** `sqt check .` (cascade: project → `src/main/java` → slice → `src/test/java`), incl. `structure.slice-package-private`, `contract.value-objects-only`, `delivery.no-framework-imports`, `no-inline-comments`, `no-thread-sleep`.
- **PITest is never a node gate** (workspace policy, ~9 min, no threshold). `trivyScan` is a push-time gate, not a node gate.
- **Contract:** `prove` 1.0.0 — `validate` (offline), `cases` (offline), `explain --format json`, `run` against a target. `leg-data.prove.md` answers `scenario.no_steps` by design: gates name the eight documents, never the glob.
- **Cluster:** `run-apps` skill (k3s in podman), shopping on `127.0.0.1:8082`, tokens via `run-apps auth` (`SHOPPING_CUSTOMER_TOKEN`). The provider is deployed as `mock-provider` (D24) and reached in-cluster; its host port is `8090` for `prove run`.
- **Prototype gate:** Storybook 8.6 gallery on `127.0.0.1:6014` — `npm run build-storybook`, then `node verify-storybook.frames.cjs http://127.0.0.1:<port> --flow flows.json` (9 stories, 4 flows, `QUALITY GATE PASSED`).
- **Docs gate:** `DOCS_CONFIG=docs/scripts/config.shopping.json python3 docs/scripts/docs-gate.py --fast` (+ `extract-data.py --check`).
- **Verification skills available:** `prove`, `run-apps` (repo skill), `review`, `demo`, `add-docs`, `sqt`, `software-delivery-platform`, `implement`, `playwright-cli`.
- **Architecture docs:** `docs/arch/microservice-java-spring/` — `index.md` (never lower a gate), `adding-a-bounded-context.md`, `arch-unit.md`, `code-structure.md`, `context-boundaries.md`, `domain-model-{aggregate,value-object,policy}.md`, `ports.md`, `http-adapter.md`, `error-handling.md`, `security.md`, `testing.md`, `integration-events.md`.

### Plan shape

1. Contracts
 - `shared-offer-model`, `delivery-configuration`, `provider-mock` (parallel)
2. Calculation
 - `delivery-estimate` -> `quoted-eta`
3. Browsing slice
 - `browsing-slice` (after `shared-offer-model`) -> `browsing-reads` (after `delivery-configuration`) -> `result-set` -> `browsing-http-api` (after `quoted-eta`)
4. Slice integration
 - `basket-estimate`, `checkout-offer-read` (parallel, after `browsing-reads` + `delivery-estimate`) -> `basket-handoff`
5. Contract on the cluster
 - `prove-harness` (after `provider-mock` + `browsing-http-api`) -> `prove-contract` -> `service-gates`
6. Prove of done
 - `prove-dod` (9 rows)
7. Evidence (parallel)
 - `documentation`, `demo-recording`, `review-branch`

---

### 1. Contracts

#### shared-offer-model
- **Goal:** one offer read type in the shared `offer/` package — `OfferContent` with `identity`(`offer_number`, `product_number`, `title`, `brand{name, verified}`, `condition`, `breadcrumb[]`), `variants{attributes[], selected[], offered}`, `price{current, prior, badge}`, `availability` (`ItemAvailability`: `available|outOfStock|unavailable`), `seller{name, account_type, recommends}`, `fulfilment{warehouse, custom_order}`, plus the provider-only sections (`media[]`, `parameters[]`, `ratings`, `other_sellers`, `returns`) and `stock{units}`; the `OfferContentRead` port; `OfferRecord` and `OfferSnapshot` retire; `OfferObservation`/`Availability`/`LastKnown` stay as the availability-decision read (checkout D53).
- **Executor:** general
- **Docs:** `04-offer-content.md` (fields, RULE-1…6); `13-slice-integration-refactor.md` change 1 + RULE-1; `09-mock-provider.md` §Contract (the provider object is the superset; `stock` never crosses the PDP wire, D9/D25); `docs/arch/microservice-java-spring/{domain-model-value-object,ports,code-structure,context-boundaries}.md`; D12, D25, A2
- **IN / OUT:** IN: the element files above; OUT: `services/shopping/src/main/java/shop/shopping/offer/{OfferContent,OfferIdentity,OfferBrand,OfferVariants,OfferPrice,ItemAvailability,OfferSeller,OfferFulfilment,OfferMedia,OfferParameter,OfferRatings,OfferOtherSellers,OfferReturns,OfferStock,OfferContentRead}.java`, `src/test/java/shop/shopping/offer/{OfferContentTest,OfferContentReadTest}.java`. **ADD ONLY** — `OfferRecord`/`OfferSnapshot` retire in the node that removes their last consumer, and that is **not one node**: `checkout-offer-read` removes the checkout's consumer, while `basket/OfferCatalog` keeps reading `OfferRecord` past it (`13-slice-integration-refactor.md` change 3, correction C13 of `spec.md`), so the basket's read retires with the node that re-points it — which this plan's Open Topics still owe. Deleting either here does not compile without editing `basket/**`/`checkout/**`, which this row forbids. NOT `basket/**`, NOT `checkout/**`, NOT `delivery/**`, NOT `application.yml`
- **checks:**
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && ./gradlew compileJava`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && ./gradlew test --tests '*OfferContent*' --tests '*Architecture*'`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && sqt check .`
- **review_prompt:** Review the work in `/Users/michal/workspace/bottega-ai-mind/eval/ecommerce`; do not inspect any other repository; if a premise below is false, say so and stop. Check `OfferContent` field by field against element 04 (required/optional, `prior` only when higher, `recommends` absent means nothing shown, `selected` as `<dimension>#<value>`), that `stock{units}` exists for the basket decision but no view type exposes it, that the port is value-objects-only, and that `offer/` still imports no framework. Report only.

#### delivery-configuration
- **Goal:** the estimate's configuration as framework-free value objects plus one port in `delivery/` — `DeliveryTimeConfiguration(version, country, timeZone, granularity, quantile, cap, weekendDays[], holidays[], defaultLane, defaultDeliveryZone, cutoffs[], transit[])` with `Lane(carrier, service, zone, days, source)`, `Cutoff(warehouse, carrier, service, time)`, `WorkingCalendar(timeZone, weekendDays[], holidays[])` derived from it, and the three faults as named errors (`DUPLICATE_LANE`, `ROW_WITHOUT_SOURCE`, `MIXED_VERSIONS`); port `DeliveryTimeConfigurationRead.read(country)`.
- **Executor:** general
- **Docs:** `08-leg-data.md` (§Shape, RULE-1…5); `07-delivery-estimate.md` §"Configuration the calculation reads" + RULE-5/9; `09-mock-provider.md` step 4 golden (the exact wire); D17, D19, D23, D27; `docs/arch/microservice-java-spring/{domain-model-value-object,ports}.md`
- **IN / OUT:** IN: nothing (pure model); OUT: `services/shopping/src/main/java/shop/shopping/delivery/{DeliveryTimeConfiguration,Lane,Cutoff,WorkingCalendar,ConfigurationFault,DeliveryTimeConfigurationRead}.java`, `src/test/java/shop/shopping/delivery/{DeliveryTimeConfigurationTest,WorkingCalendarTest}.java`. NOT `basket/**`, NOT `offer/**`, NOT `browsing/**` (no such package yet), NOT `application.yml`
- **checks:**
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && ./gradlew test --tests '*DeliveryTimeConfiguration*' --tests '*WorkingCalendar*'`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && sqt check .`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && ! grep -rn "import org.springframework" src/main/java/shop/shopping/delivery/`
- **review_prompt:** Review the work in `/Users/michal/workspace/bottega-ai-mind/eval/ecommerce`; do not inspect any other repository; if a premise below is false, say so and stop. Check the configuration against element 08's shape field by field and against the wire in `mock-provider.prove.md` step 4, that the calendar is derived (never a second maintained list), that the three faults are the only ones raised and are named exactly, that no clock and no time zone default is hard-coded, and that the port carries no HTTP type. Report only.

#### provider-mock
- **Goal:** the simulated provider as one logic-free container plus its deployment — `prototypes/mock/mock.js` serving the eight bodies of `mock-provider.prove.md` verbatim on `8090` from a single seeded document, `manifests/mock-provider/` (Deployment + Service + kustomization), the base URL literal in `manifests/shopping/kustomization.yaml`, and `prove run` green for all eight steps.
- **Executor:** general
- **Docs:** `09-mock-provider.md` (§Contract, §Gate, RULE-1…7, §Runtime and owner); `prototypes/mock-provider.prove.md`; `.agents/skills/run-apps/SKILL.md` (§manifests, §overrides — overrides live in `manifests/<service>/`, never in the service tree); D8, D24, D25
- **IN / OUT:** IN: the prove document (the goldens are the contract); OUT: `docs/specs/browsing-delivery/prototypes/mock/{mock.js,seed.json}`, `.agents/skills/run-apps/manifests/mock-provider/{deployment.yaml,service.yaml,kustomization.yaml}`, `.agents/skills/run-apps/manifests/shopping/kustomization.yaml` (one `browsing-provider-base-url` literal), `.agents/skills/run-apps/SKILL.md` (one row in the topology table). NOT `services/shopping/src/**`, NOT the goldens, NOT `prove.yaml`
- **checks:**
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/docs/specs/browsing-delivery && node --check prototypes/mock/mock.js`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/docs/specs/browsing-delivery && prove explain prototypes/mock-provider.prove.md --config prototypes/prove.yaml --env local --format json | jq -e '.data.files[0].steps | length == 8'`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce && python3 -c "import yaml;[yaml.safe_load(open(p)) for p in ['.agents/skills/run-apps/manifests/mock-provider/deployment.yaml','.agents/skills/run-apps/manifests/mock-provider/service.yaml','.agents/skills/run-apps/manifests/mock-provider/kustomization.yaml']]"`
- **review_prompt:** Review the work in `/Users/michal/workspace/bottega-ai-mind/eval/ecommerce`; do not inspect any other repository; if a premise below is false, say so and stop. Check that the container is logic-free — bodies equal the goldens byte for byte, no arithmetic, no calendar, no clock — that it invents no number element 09 does not state, that the two refusals answer `404` with the named codes, and that the manifest adds a Deployment+Service without touching the shopping service tree. Report only.

### 2. Calculation

#### delivery-estimate
- **Goal:** `DeliveryEstimate` — the pure calculation of element 07: `dispatch day` from the cut-off and the working calendar, transit from configuration, `eta_date` = walk of working days from the day after dispatch, and a **named reason** for every absent date (`OUT_OF_STOCK`, `UNAVAILABLE`, `CUSTOM_ORDER`, `NO_LEG_DATA`, `NO_CUTOFF_CONFIGURED`) with `blocked_items[]`; the answer carries its computation (`dispatchDay`, `transitDays`, `calendar`); p50, no cap, per shipment, no aggregation; no clock inside (the instant arrives in the request).
- **Executor:** general
- **Docs:** `07-delivery-estimate.md` (inputs/outputs, RULE-1…9); `prototypes/delivery-estimate.prove.md` (the document **is** the specification — 20 cases); `08-leg-data.md` RULE-1…5; `docs/arch/microservice-java-spring/domain-model-policy.md`; D16–D22
- **IN / OUT:** IN: `delivery/{DeliveryTimeConfiguration,WorkingCalendar,DeliveryTimeConfigurationRead}`; OUT: `services/shopping/src/main/java/shop/shopping/delivery/{DeliveryEstimate,Shipment,EstimateAnswer,EstimateReason,BlockedItem}.java`, `src/test/java/shop/shopping/delivery/DeliveryEstimateTest.java` (one parameterised row per prove case). NOT `basket/BasketDeliveryEstimate.java` (owned by `basket-estimate`), NOT `offer/**`, NOT the HTTP layer
- **checks:**
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && ./gradlew test --tests '*DeliveryEstimate*'`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && sqt check .`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/docs/specs/browsing-delivery && prove cases prototypes/delivery-estimate.prove.md | wc -l | tr -d ' ' | grep -qx 20`
- **review_prompt:** Review the work in `/Users/michal/workspace/bottega-ai-mind/eval/ecommerce`; do not inspect any other repository; if a premise below is false, say so and stop. Walk all 20 cases of `prototypes/delivery-estimate.prove.md` against the test table row by row (dispatch day, transit days, calendar, eta date, reason, blocked items), check that counting starts the day after dispatch, that a holiday and a weekend both move the date, that the quantile and cap are read from configuration and never invented, and that no clock, zone default or carrier claim enters the calculation. Report only.

#### quoted-eta
- **Goal:** `QuotedEta` — the L1 sentence object of element 06: `line_shown`, `eta_date`, `relative`, `occasion`, `cutoff`, `cost`, `free_when`, `reason`; **no date, no line** (D15), a cost of `0,00` only with its condition, an unknown cost printed not at all (`null` ≠ `0,00`), and never a carrier's guarantee wording.
- **Executor:** general
- **Docs:** `06-quoted-eta.md` (fields, RULE-1…6, 15 cases in `prototypes/quoted-eta.prove.md`); `delivery/DeliveryRates.java` (cost and the SMART-free rule); `07-delivery-estimate.md` §Output; D14, D15, D20
- **IN / OUT:** IN: `delivery/EstimateAnswer` (previous node), `delivery/DeliveryRates`; OUT: `services/shopping/src/main/java/shop/shopping/delivery/{QuotedEta,QuotedEtaRender}.java`, `src/test/java/shop/shopping/delivery/QuotedEtaTest.java`. NOT `delivery/DeliveryEstimate.java`, NOT `browsing/**`, NOT `basket/**`
- **checks:**
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && ./gradlew test --tests '*QuotedEta*'`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && sqt check .`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/docs/specs/browsing-delivery && prove cases prototypes/quoted-eta.prove.md | wc -l | tr -d ' ' | grep -qx 15`
- **review_prompt:** Review the work in `/Users/michal/workspace/bottega-ai-mind/eval/ecommerce`; do not inspect any other repository; if a premise below is false, say so and stop. Walk the 15 cases of `prototypes/quoted-eta.prove.md`: a shown line always carries a date, `occasion`/`relative` decorate only, `null` cost is absent and `0,00` carries `free_when`, and no string borrows a carrier guarantee. Report only.

### 3. Browsing slice

#### browsing-slice
- **Goal:** `shop.shopping.browsing` exists as a slice: package with its own controllers/services/model, `browsing/.sqt.yaml` with the four `structure.slice-*` ids, the six ArchUnit rule fields (adapters/services/model × dependencies/isolation), `browsingDependsOnNoBasketType`/`browsingDependsOnNoCheckoutType`, `sharedModelDependsOnNoSlice` naming the third slice, the browsing error codes on the one advice, and the service description updated to three slices.
- **Executor:** general
- **Docs:** `14-browsing-slice-boundaries.md` (change 1–5, RULE-1…5); `docs/arch/microservice-java-spring/{arch-unit,code-structure,context-boundaries,error-handling}.md`; `services/shopping/src/main/java/shop/shopping/basket/.sqt.yaml` (the model to copy); D6
- **IN / OUT:** IN: `ArchitectureTest.java`, `ArchitectureDescription.java`, the other slices' `.sqt.yaml`; OUT: `services/shopping/src/main/java/shop/shopping/browsing/{package-info.java,.sqt.yaml}`, `src/test/java/shop/shopping/ArchitectureTest.java` (+6 fields, +2 mutual rules, widened `sharedModelDependsOnNoSlice`), `src/test/java/shop/shopping/ArchitectureDescription.java` (only if a factory signature needs it), `src/main/java/shop/shopping/BasketErrorAdvice.java` (`OFFER_NOT_FOUND`, `PAGE_OUT_OF_RANGE`, `NO_RESULTS`, `QUERY_REQUIRED` status rows), `services/shopping/AGENTS.md:1`. NOT `AppConfiguration.java` (routes come with their controllers), NOT any `offer/`/`delivery/` file
- **checks:**
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && ./gradlew test --tests '*Architecture*'`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && sqt check .`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && test -f src/main/java/shop/shopping/browsing/.sqt.yaml`
- **review_prompt:** Review the work in `/Users/michal/workspace/bottega-ai-mind/eval/ecommerce`; do not inspect any other repository; if a premise below is false, say so and stop. Check that the new slice carries the same four `structure.*` ids as `basket`/`checkout` without loosening them, that all six ArchUnit fields plus both mutual non-dependency rules exist and are non-vacuous, that `sharedModelDependsOnNoSlice` names all three slices, and that the error codes reuse the one advice with the basket's envelope. Report only.

#### browsing-reads
- **Goal:** the slice's adapters — provider HTTP client(s) mapping the element-09 bodies into `offer/OfferContent`, the two result-set answers and `delivery/DeliveryTimeConfiguration`; `browsing.provider.{base-url, fault, timeouts}` configuration bound to a properties record; strict JSON (unknown property fails); `404 OFFER_NOT_FOUND` / `404 NO_CONFIGURATION` surfaced as the slice's own errors; the three checkout-compatible fault profiles (`none|price-changed|unavailable`) preserved on the shared read so checkout's DoD rows keep their red runs.
- **Executor:** general
- **Docs:** `09-mock-provider.md` RULE-1…7; `13-slice-integration-refactor.md` change 3 + RULE-1/2; `services/shopping/docs/offer-fixture.md` (§fault vocabulary — the contract the fixture honoured); `docs/arch/microservice-java-spring/{ports,http-adapter,infrastructure-json}.md`; D8, D24, D25, D29
- **IN / OUT:** IN: `offer/OfferContentRead`, `delivery/DeliveryTimeConfigurationRead`, `browsing/` package; OUT: `services/shopping/src/main/java/shop/shopping/browsing/{ProviderOfferRead,ProviderResultSetRead,ProviderConfigurationRead,BrowsingProviderProperties,BrowsingConfiguration,OfferNotFound,ConfigurationMissing}.java`, `src/main/resources/application.yml` (one `browsing.provider:` block), `src/test/java/shop/shopping/browsing/{ProviderOfferReadTest,ProviderConfigurationReadTest}.java`. NOT `AppConfiguration.java`, NOT controllers, NOT `basket/**`, NOT `checkout/**`
- **checks:**
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && ./gradlew test --tests '*Provider*' --tests '*Architecture*'`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && sqt check .`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && ! grep -rn "java.net.http\|RestClient\|WebClient" src/main/java/shop/shopping/offer/ src/main/java/shop/shopping/delivery/`
- **review_prompt:** Review the work in `/Users/michal/workspace/bottega-ai-mind/eval/ecommerce`; do not inspect any other repository; if a premise below is false, say so and stop. Check that the adapters map every section of the goldens and nothing else, that a malformed or unknown field fails loudly, that the two refusals become the slice's named errors rather than `500`, that the fault profiles still cover checkout's three red runs, and that no HTTP type escapes into `offer/` or `delivery/`. Report only.

#### result-set
- **Goal:** `ResultSet` and its rules — `pages = ceil(total / page_size)` with `page_size` server configuration and a request override stated in the answer, a page past the end is a refusal never a clamp, a facet narrows the set and its count stays the provider's, zero results is `state error_no_results` + `404`, unknown sort falls back to `relevance` with `listed_default_order`, one row per product with `zobacz N ofert`, and `item_count` distinct from `items[]`.
- **Executor:** general
- **Docs:** `05-result-set.md` (fields, RULE-1…6, paging/facets/ordering/result-item/one-row families, 21 cases in `prototypes/result-set.prove.md`); `10-catalog-api.md` RULE-1/3/5; `11-search-api.md` RULE-2/4; D25
- **IN / OUT:** IN: `browsing/ProviderResultSetRead`; OUT: `services/shopping/src/main/java/shop/shopping/browsing/{ResultSet,ResultItem,Facet,AppliedFacet,ResultSetState,ResultSetQuery,PageRefused,NoResults}.java`, `src/test/java/shop/shopping/browsing/ResultSetTest.java` (one row per prove case). NOT controllers, NOT `AppConfiguration.java`
- **checks:**
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && ./gradlew test --tests '*ResultSet*'`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && sqt check .`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/docs/specs/browsing-delivery && prove cases prototypes/result-set.prove.md | wc -l | tr -d ' ' | grep -qx 21`
- **review_prompt:** Review the work in `/Users/michal/workspace/bottega-ai-mind/eval/ecommerce`; do not inspect any other repository; if a premise below is false, say so and stop. Walk the 21 cases of `prototypes/result-set.prove.md` against the test table, and check that paging arithmetic is ours (`page_size`/`pages` never taken from the provider), that facet counts are echoed not recomputed, and that `item_count` is not `items[]`. Report only.

#### browsing-http-api
- **Goal:** the three read routes and their view models — `GET /catalog/{categoryId}`, `GET /search`, `GET /offers/{offerNumber}` answering element 05/04+06 shapes; `401` before any read; `404 PAGE_OUT_OF_RANGE` / `404 NO_RESULTS` / `422 QUERY_REQUIRED` / `404 OFFER_NOT_FOUND`; the `confirm_at` probe honoured only behind `browsing.estimate.confirm-at-probe`; offer answers content **and** date in one call, and an un-arrivable date travels inside the body (`line_shown: false` + `reason`), never as an HTTP error; four `SCOPE_customer` matchers appended above `denyAll`.
- **Executor:** general
- **Docs:** `10-catalog-api.md` (steps 1–5, RULE-1…5); `11-search-api.md` (steps 1–4, RULE-1…4); `12-offer-api.md` (steps 1–4, RULE-1…5 including the probe); `prototypes/{catalog,search,offer}-api.prove.md`; `docs/arch/microservice-java-spring/{http-adapter,security,error-handling}.md`; D13, D20, D26
- **IN / OUT:** IN: `browsing/ResultSet`, `delivery/QuotedEta`, `browsing/Provider*`; OUT: `services/shopping/src/main/java/shop/shopping/browsing/{CatalogController,SearchController,OfferController,CatalogView,SearchView,OfferView,QuotedEtaView,PageParameters,OfferNumber}.java`, `src/main/java/shop/shopping/AppConfiguration.java` (four matchers), `src/test/java/shop/shopping/browsing/{CatalogControllerTest,SearchControllerTest,OfferControllerTest,OfferProbeClockTest}.java`. NOT `BasketErrorAdvice.java`, NOT `basket/**`, NOT `checkout/**`
- **checks:**
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && ./gradlew test --tests '*CatalogController*' --tests '*SearchController*' --tests '*OfferController*' --tests '*Architecture*'`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && sqt check .`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/docs/specs/browsing-delivery && for f in catalog-api search-api offer-api; do prove validate prototypes/$f.prove.md || exit 1; done`
- **review_prompt:** Review the work in `/Users/michal/workspace/bottega-ai-mind/eval/ecommerce`; do not inspect any other repository; if a premise below is false, say so and stop. Check each of the 13 route steps in the three prove documents against the controllers (status, body, subset allowed only where RULE-1 allows it), that `confirm_at` is ignored when the flag is off, that an unknown sort falls back and says so, that a missing token answers `401` before any provider call, and that no second advice or second error vocabulary appears. Report only.

### 4. Slice integration

#### basket-estimate
- **Goal:** the basket reads the same calculation — `ShipmentEstimates` answers one `EstimateAnswer` per shipment (never a max/min), `BasketContent` renders the computed date instead of the configured range, `BasketDeliveryEstimate` and `basket.estimate.*` retire, the basket route accepts the same `confirm_at` probe, and the 13 `deliveryEstimate` goldens are rewritten in this same change (DoD9).
- **Executor:** general
- **Docs:** `13-slice-integration-refactor.md` change 2/4 + RULE-2/3/4; `07-delivery-estimate.md` RULE-8; `docs/specs/basket/05-basket-delivery-estimate.md` (the contract this replaces) and `log.md` D16/D36/D58 (the decision it retires); `docs/arch/microservice-java-spring/{domain-model-policy,persistence-adapters}.md`; D12, D22, D26
- **IN / OUT:** IN: `delivery/DeliveryEstimate`, `delivery/DeliveryTimeConfigurationRead`; OUT: `services/shopping/src/main/java/shop/shopping/basket/{ShipmentEstimates,BasketContent,BasketController,BasketConfiguration}.java`, deletes `basket/BasketDeliveryEstimate.java`, `src/main/resources/application.yml` (`basket.estimate` block removed), `k8s/base/configmap.yaml:41-44` (four keys removed), `src/test/java/shop/shopping/basket/{ShipmentEstimatesTest,BasketContentTest,BasketControllerTest,BasketConfigurationTest,BasketHandoffTest,BasketSelectionControllerTest,BasketItemsControllerTest}.java`, `docs/specs/basket/prototypes/basket-api.prove.md` (13 goldens). NOT `docs/specs/basket/prototypes/prove-local.sh` (owned by `prove-harness`), NOT `checkout/**`
- **checks:**
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && ./gradlew test --tests '*Basket*' --tests '*ShipmentEstimates*' --tests '*Architecture*'`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && sqt check .`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce && prove validate docs/specs/basket/prototypes/basket-api.prove.md`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce && ! grep -rn "basket.estimate" services/shopping/src/main/resources services/shopping/k8s`
- **review_prompt:** Review the work in `/Users/michal/workspace/bottega-ai-mind/eval/ecommerce`; do not inspect any other repository; if a premise below is false, say so and stop. Check that the basket keeps one estimate per seller shipment and shows the shipment's own computed date (no max, no min, no range), that no configured 2–4 day value survives in code, `application.yml`, the ConfigMap or the goldens, that the probe is the only way a fixed date reaches a golden, and that the rewritten goldens assert a date the calculation produces. Report only.

#### checkout-offer-read
- **Goal:** checkout reads the one offer model — `OfferSnapshotRead`/`FixtureOfferSnapshotRead` retire in favour of the shared `OfferContentRead`; repricing and the guard consume the same availability the PDP shows; `checkout.catalogue.fault` moves to the shared adapter's fault profiles without changing any checkout answer.
- **Executor:** general
- **Docs:** `13-slice-integration-refactor.md` change 1/3 + RULE-1; `docs/specs/checkout/14-offer-price-read.md` (§Port, failure table) and `log.md` D39, D46, D52, D53; `docs/arch/microservice-java-spring/{ports,context-boundaries}.md`; D12
- **IN / OUT:** IN: `offer/OfferContentRead`; OUT: `services/shopping/src/main/java/shop/shopping/checkout/{OfferSnapshotRead,OfferSnapshotReadConfiguration}` deleted/adjusted, `checkout/{FixtureOfferSnapshotRead,CheckoutRepricing,CheckoutGuard,CheckoutConfiguration}.java`, `src/test/java/shop/shopping/checkout/{OfferSnapshotReadTest,CheckoutRepricingTest}.java`, `src/main/resources/application.yml` (`checkout.catalogue.fault` re-pointed). NOT `basket/**`, NOT `browsing/**`
- **checks:**
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && ./gradlew test --tests '*Checkout*' --tests '*Repricing*' --tests '*Architecture*'`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && sqt check .`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce && prove validate docs/specs/checkout/prototypes/checkout-api.prove.md`
- **review_prompt:** Review the work in `/Users/michal/workspace/bottega-ai-mind/eval/ecommerce`; do not inspect any other repository; if a premise below is false, say so and stop. Check that exactly one offer read type crosses the slices, that checkout's `repriced|stale|unavailable` split still comes out of the shared read unchanged, that the three fault profiles still reproduce checkout's red runs, and that no checkout answer changes. Report only.

#### basket-handoff
- **Goal:** the add-to-basket boundary of element 15 proven on the new routes — a cold page does `GET /baskets` then `PATCH /baskets/{id}/items/{offerId}` with an offer number served by `/offers`, the answer is the whole basket, no reservation happens, and the offer route never creates a basket.
- **Executor:** general
- **Docs:** `15-basket-handoff.md` (§Reused surface, §"The one behaviour a PDP must know", RULE-1…4); `docs/specs/basket/07-basket-http-api.md`; D28
- **IN / OUT:** IN: `browsing/OfferController`, `basket/BasketItemsController`; OUT: `services/shopping/src/test/java/shop/shopping/browsing/{OfferHandoffTest,BrowsingNoReservationTest}.java`. NOT production code in either slice unless a test exposes a defect (then the smallest fix + its own test)
- **checks:**
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && ./gradlew test --tests '*OfferHandoff*' --tests '*BrowsingNoReservation*' --tests '*Architecture*'`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && sqt check .`
- **review_prompt:** Review the work in `/Users/michal/workspace/bottega-ai-mind/eval/ecommerce`; do not inspect any other repository; if a premise below is false, say so and stop. Check that the test proves the two-call cold add against a real basket id from `GET /baskets`, that no offer route creates a basket, that no stock is reserved on any browsing read, and that a refusal comes back in the basket's vocabulary. Report only.

### 5. Contract on the cluster

#### prove-harness
- **Goal:** one runner for the browsing contract — `prototypes/prove-local.sh` (cluster verdict, both targets: service `8082`, provider `8090`, per-document `--var base_url` because a document's own vars outrank the config, token mint through `run-apps auth`, the tier assertion, `--dry-run`), `prove.yaml` env for the cluster, `services/shopping/scripts/prove-browsing.sh`, the basket runner's `est_from`/`est_to` retirement (deleted with the range it derived), and the AGENTS.md gate row.
- **Executor:** general
- **Docs:** `10-catalog-api.md` §Spec artifact; `09-mock-provider.md` §Gate; the precedents `docs/specs/basket/prototypes/prove-local.sh` and `docs/specs/checkout/prototypes/prove-local.sh`; `.agents/skills/run-apps/SKILL.md`; D24, D26
- **IN / OUT:** IN: the four prove documents, `run-apps`; OUT: `docs/specs/browsing-delivery/prototypes/{prove-local.sh,prove.yaml}`, `services/shopping/scripts/prove-browsing.sh` (exec shim), `docs/specs/basket/prototypes/prove-local.sh` (est vars out, `confirm_at` in), `docs/specs/checkout/prototypes/prove-local.sh` (if its assertions named the estimate), `services/shopping/AGENTS.md` (one gate row). NOT the goldens (their own nodes), NOT service code
- **checks:**
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce && bash -n docs/specs/browsing-delivery/prototypes/prove-local.sh && test -x docs/specs/browsing-delivery/prototypes/prove-local.sh`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce && bash -n docs/specs/basket/prototypes/prove-local.sh && ! grep -q est_from docs/specs/basket/prototypes/prove-local.sh`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/docs/specs/browsing-delivery && prove explain prototypes/mock-provider.prove.md --config prototypes/prove.yaml --env local --format json | jq -e '.data.files[0].steps | length == 8'`
- **review_prompt:** Review the work in `/Users/michal/workspace/bottega-ai-mind/eval/ecommerce`; do not inspect any other repository; if a premise below is false, say so and stop. Check the runner against the basket precedent and the corrections: every environment value travels as `--var`, `base_url` is passed per document (`8082` for routes, `8090` for the provider), the tier assertion still proves `--var` outranks the document, no secret or date is typed by hand, and the retired `est_from`/`est_to` derivation left nothing behind. Report only.

#### prove-contract
- **Goal:** run the whole contract green on a GREEN local cluster — provider 8 steps, catalog 5, search 4, offer 4, basket 24, checkout 24 — including the red runs the single pass cannot reach (invalid lane configuration, `NO_CONFIGURATION`, unconfigured country, checkout's fault profiles), and fix the defects the run exposes.
- **Executor:** general
- **Docs:** `spec.md` §Prove Definition of Done row DoD8; the four browsing prove documents; `docs/specs/basket/prototypes/basket-api.prove.md`; `docs/specs/checkout/prototypes/checkout-api.prove.md`
- **IN / OUT:** IN: the runner, the deployed `mock-provider` and `shopping`; OUT: defect fixes inside `services/shopping/{src,scripts}`, `docs/specs/browsing-delivery/prototypes/mock/`, `manifests/mock-provider/`, and a run log in the node's report. NOT the spec, NOT the goldens
- **checks:**
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce && bash docs/specs/browsing-delivery/prototypes/prove-local.sh`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce && bash docs/specs/basket/prototypes/prove-local.sh`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce && bash docs/specs/checkout/prototypes/prove-local.sh`
- **review_prompt:** Review the work in `/Users/michal/workspace/bottega-ai-mind/eval/ecommerce`; do not inspect any other repository; if a premise below is false, say so and stop. Compare each observed run with its document step by step; report every step whose golden was weakened, skipped or edited to pass, every red run that was not executed, and any date asserted only because the probe made it convenient. Report only.

#### service-gates
- **Goal:** close the build-side gates on the finished branch — full `./gradlew build` (JaCoCo 80 % INSTRUCTION, SpotBugs, ArchUnit with the third slice), `sqt check .`, the prototype gate (9 stories, 4 flows) and the offline prove gates (8 documents validate, 21/21/15/20 cases, 5/4/4/8 steps).
- **Executor:** general
- **Docs:** `spec.md` §Prove Definition of Done (DoD1–DoD7); `docs/arch/microservice-java-spring/{index,arch-unit,testing}.md`; `docs/specs/browsing-delivery/prototypes/.storybook/{package.json,flows.json}`
- **IN / OUT:** IN: the whole branch; OUT: the smallest fixes that make the gates pass, plus tests where coverage of the new slice falls short. NOT a threshold, an exclusion or an ArchUnit rule (never lowered)
- **checks:**
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && ./gradlew build`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && sqt check .`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/docs/specs/browsing-delivery && for f in catalog-api search-api offer-api mock-provider offer-content result-set quoted-eta delivery-estimate; do prove validate prototypes/$f.prove.md || exit 1; done`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/docs/specs/browsing-delivery/prototypes/.storybook && npm run build-storybook && python3 -c "import json;d=json.load(open('storybook-static/index.json'));assert len(d['entries'])==9"`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/docs/specs/browsing-delivery/prototypes/.storybook && bash -c 'python3 -m http.server 6024 --directory storybook-static >/dev/null 2>&1 & pid=$!; for i in $(seq 50); do curl -sf -o /dev/null http://127.0.0.1:6024/index.json && break; sleep 0.2; done; node verify-storybook.frames.cjs http://127.0.0.1:6024 --flow flows.json; rc=$?; kill $pid; exit $rc'`
- **review_prompt:** Review the work in `/Users/michal/workspace/bottega-ai-mind/eval/ecommerce`; do not inspect any other repository; if a premise below is false, say so and stop. Check that no gate threshold, exclusion, coverage figure or ArchUnit rule was weakened to pass, that the browsing slice carries its own `.sqt.yaml` without loosening the cascade, that all three mutual non-dependency directions are asserted, and that no prove document was edited to fit the code. Report only.

### 6. Prove of done

#### prove-dod
- **Goal:** execute all nine rows of `spec.md` §Prove Definition of Done and record command, observed value and verdict in `docs/specs/browsing-delivery/prove-of-done.md` — including DoD8 (`prove run` green) and DoD9 (the basket goldens rewritten with the range).
- **Executor:** general
- **Docs:** `spec.md` §Prove Definition of Done (DoD1–DoD9)
- **IN / OUT:** IN: the finished branch, the cluster, both runners; OUT: `docs/specs/browsing-delivery/prove-of-done.md` plus defect fixes the rows expose. NOT the spec
- **checks:**
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce && test -f docs/specs/browsing-delivery/prove-of-done.md`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce && test "$(grep -c '^| DoD' docs/specs/browsing-delivery/prove-of-done.md)" -ge 9`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce && ! grep -q '| FAIL |' docs/specs/browsing-delivery/prove-of-done.md`
- **review_prompt:** Review the work in `/Users/michal/workspace/bottega-ai-mind/eval/ecommerce`; do not inspect any other repository; if a premise below is false, say so and stop. Check every DoD row: executed, with an observed value that is not a restatement of the expectation, DoD8 recorded from a real run against the deployed provider and service, DoD9 recorded from the rewritten goldens, and no row marked PASS by an `exists`-style assertion where the DoD requires a value. Report only.

### 7. Evidence

#### documentation
- **Goal:** regenerate the shopping docset for the browsing slice with the `add-docs` skill — system, integrator, operations and business documents plus generated chapters — describing the three read routes, the provider, the computed estimate and the three slices.
- **Executor:** general
- **Docs:** `docs/specs/browsing-delivery/*`; `docs/scripts/README.md`; `docs/scripts/config.shopping.json`; the existing `docs/shopping/**`
- **IN / OUT:** IN: the finished code + the spec; OUT: `docs/shopping/{system,integrator,runbook,business,gaps}/*.md`, `docs/shopping/diagrams/*.mmd`, `docs/generated/shopping/**`, `docs/templates-shopping/**` if a segment is new, `docs/*shopping*.qmd`. NOT `services/**`, NOT `docs/specs/**`
- **checks:**
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce && DOCS_CONFIG=docs/scripts/config.shopping.json python3 docs/scripts/extract-data.py --check`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce && DOCS_CONFIG=docs/scripts/config.shopping.json python3 docs/scripts/docs-gate.py --fast`
- **review_prompt:** Review the work in `/Users/michal/workspace/bottega-ai-mind/eval/ecommerce`; do not inspect any other repository; if a premise below is false, say so and stop. Check that every claim in the regenerated shopping docset traces to an evidence `path:line` that still exists, that the three read routes, the provider and the computed estimate appear, that no "2–4 day range" statement survived, and that no generated chapter was hand-edited. Report only.

#### demo-recording
- **Goal:** record a chaptered demo of the finished slice from the DoD rows (apply the `demo` skill: scenarios → publish → one video → chapters), then attach the video + public URL to spec ticket #167.
- **Executor:** general
- **Docs:** `spec.md` §Prove Definition of Done (scenarios come from DoD5–DoD9); the `demo` skill
- **IN / OUT:** IN: the running service (`http://127.0.0.1:8082`) and the provider; OUT: `demo/browsing-delivery/{scenarios.md,record.js,chapters.json,browsing-delivery.webm,browsing-delivery.chapters.mkv}`; comment on #167 via `software-delivery-platform`
- **checks:**
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce && test -f demo/browsing-delivery/scenarios.md && test -f demo/browsing-delivery/browsing-delivery.chapters.mkv`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce && ffprobe -v error -show_entries chapter=start_time,end_time:chapter_tags=title demo/browsing-delivery/browsing-delivery.chapters.mkv | grep -q 'TAG:title='`
- **review_prompt:** Review the work in `/Users/michal/workspace/bottega-ai-mind/eval/ecommerce`; do not inspect any other repository; if a premise below is false, say so and stop. Check the chapters against the DoD rows they claim to demonstrate: one chapter per scenario, the listing, the query, the PDP with its date, an absent date with its reason, and the basket showing the computed date. Report only.

#### review-branch
- **Goal:** review the whole `feat/browsing-delivery` diff against the spec and the architecture docs; report findings to plan ticket #184 and this plan's Open Topics — do not edit files.
- **Executor:** review
- **Docs:** `docs/specs/browsing-delivery/*` (spec.md, elements, goldens); `docs/arch/microservice-java-spring/*`
- **IN / OUT:** IN: the branch diff (merge-base `main` → HEAD) plus the spec; OUT: a findings report (issues · risks · gaps, each with `file:line`), returned as the final message and posted on #184

---

## DoD coverage

| Rows | Owning node(s) |
|---|---|
| DoD1–DoD4 | `service-gates` (offline validate + case counts), `prove-dod` |
| DoD5 | `browsing-http-api` (route shapes), `prove-harness`, `prove-dod` |
| DoD6 | `provider-mock` (8 steps), `prove-harness`, `prove-dod` |
| DoD7 | `service-gates` (build + static server + verify, 9 stories / 4 flows) |
| DoD8 | `prove-contract` (provider + routes live), `prove-dod` |
| DoD9 | `basket-estimate` (goldens + config paths), `prove-harness` (runner no longer derives the range), `prove-dod` |
| all 9 | `prove-dod` (executes and records) |

## Open Topics

- **D17 is still an assumption.** p50 was accepted on "cool", not on a commitment decision; the calculation must make the quantile a configuration read so p90 or two numbers are a config change, not a code change.
- **The facet column is seed-sized.** The capture shows 13 groups; the provider's seeded answer carries two (`mock-provider.prove.md` step 6). Element 02's full facet column stays prototype-only until a real catalog exists.
- **`Source.observed` still has no author** (M4): with no order history the estimate stays `configured`, and DoV4 stays not measurable.
- **`availability` is provider-stated (A4).** No warehouse port is added; `stock{units}` from the seed only feeds the basket's availability decision, and the capture's `z N sztuk` stays excluded (D9).
- **Deferred by the spec, not by this plan:** the set block (`Zamów zestaw w jednej przesyłce`, Q15) and L2 (D14, #121).
- **#157 must actually close.** D29 absorbs `refactor wave 2`; if the branch lands without its intent (adapters beside their value objects), #157 reopens the same move.
- **`prove run` for the provider needs the cluster-side deployment** (`mock-provider`, D24). That is a change to `run-apps`' manifests, not to `services/*` — a reviewer of the service may not expect it.
- **Capture artefacts stay artefacts:** `1 z 6`, the 1945+47+8+1 = 2001 sum against `total 2000`, and the `page_size 60` seed.
