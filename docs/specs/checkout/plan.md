# checkout — Implementation Plan

Session: `2026-11-30T19:16:24Z` · branch `feat/checkout-spec` (spec `e2dc14d`) · spec ticket #102 (closed) · plan ticket #123

## Tickets

- Spec ticket: [#102 checkout — specification session](https://github.com/michal-michaluk/ecommerce-eval/issues/102) (closed)
- Plan ticket: [#123 checkout — implementation plan](https://github.com/michal-michaluk/ecommerce-eval/issues/123)
- Element issues: #103–#117 (children of #102)
- Impl: sub-tasks #124–#147, report [#148](https://github.com/michal-michaluk/ecommerce-eval/issues/148), PR [#149](https://github.com/michal-michaluk/ecommerce-eval/pull/149)

## Baseline

- **Branch:** PR #122 (the spec) merges to `main` first; implementation branches `feat/checkout` off `main` (D43). Until then this plan sits on `feat/checkout-spec`.
- **Working tree:** clean at session start; the only new changes are this plan and the spec corrections logged as D41–D51.
- **Scope authority:** `docs/specs/checkout/index.md` (45 DoD rows) and the element files. `log.md` is the register — D1–D51 bind the implementation.
- **No frontend:** elements 01/02 ship as their wire contract plus the existing Storybook prototype (D41).
- **Delivery catalogue on the wire:** two enabled entries, `ALLEGRO_ONE_BOX` (`0` / listPrice `10490`) and `COURIER` (`14990`); fixture rows stay prototype-only (D47).

## Implementation Plan

### Available Infrastructure

- **Build:** Gradle wrapper in `services/shopping`, Java 25 toolchain, Spring Boot 4.1.0; `./gradlew build` also runs SpotBugs + JaCoCo `jacocoTestCoverageVerification` at **80 % INSTRUCTION** and ArchUnit.
- **Test:** JUnit 5 + AssertJ, MockMvc, Testcontainers (PostgreSQL + Keycloak), Awaitility, Spring Security Test, ArchUnit 1.4.2. `test` excludes `**/e2e/**`.
- **Lint / static:** `sqt check .` (cascade: project → `src/main/java` → slice → `src/test/java`), SpotBugs + findsecbugs, `no-inline-comments`, `no-thread-sleep`.
- **PITest is never a node gate.** It is ~9 min per run, enforces no threshold, and the workspace forbids mutation testing during development. Once, on the finished branch, at most.
- **Contract:** `prove` 0.1.0 — `prove validate` (offline), `prove explain --format json`, `prove run` against the cluster. Scenario `docs/specs/checkout/prototypes/checkout-api.prove.md` (24 steps) and `prototypes/prove.yaml`.
- **Cluster:** `run-apps` skill (k3s in podman), shopping on `127.0.0.1:8082`, tokens via `run-apps auth` (`SHOPPING_CUSTOMER_TOKEN`, `SHOPPING_SERVICE_TOKEN`).
- **Prototype gate:** Storybook 8 gallery in `docs/specs/checkout/prototypes/.storybook` — `npm run build-storybook` (7 index entries) and `node verify-storybook.frames.cjs <url> --flow flows.json` (4 flows, 32 anchors).
- **Docs gate:** `DOCS_CONFIG=docs/scripts/config.shopping.json python3 docs/scripts/docs-gate.py` (smoke, drift, evidence, diagram, purity, links, composition, artifacts).
- **Verification skills available:** `prove`, `run-apps`, `review`, `demo`, `add-docs`, `sqt`, `software-delivery-platform`, `implement`.
- **Architecture docs:** `docs/arch/microservice-java-spring/` — `index.md` (phase gates, never lower a gate), `code-structure.md`, `adding-a-bounded-context.md`, `arch-unit.md`, `ports.md`, `persistence-adapters.md`, `http-adapter.md`, `error-handling.md`, `security.md`, `testing.md`, `context-boundaries.md`, `infrastructure-json.md`, `domain-model-{aggregate,value-object,events,policy}.md`.

### Plan shape

1. Contract surface
 - `kernel-contracts` -> `basket-archive`, `error-contract` (parallel)
2. Checkout core (parallel, after `kernel-contracts`)
 - `checkout-process`, `delivery-catalogue`, `payment-confirmation`, `offer-price-read`, `crm-customer-data`
3. Intake
 - `checkout-intake` (after `checkout-process` + `basket-archive`)
4. Calculations and decisions (parallel, after `checkout-process` + `offer-price-read` + `delivery-catalogue`)
 - `checkout-repricing`, `delivery-methods-policy`, `order-composition`
5. Guard
 - `checkout-guard` (after `checkout-repricing` + `delivery-methods-policy`)
6. Handover
 - `order-handover` (after `order-composition` + `error-contract`)
7. HTTP API
 - `checkout-http-api` (after `checkout-guard` + `order-handover` + `checkout-intake` + `payment-confirmation`)
8. Contract on the cluster
 - `prove-harness` -> `prove-contract` -> `service-gates`
9. Prove of done
 - `prove-dod` (45 rows)
10. Evidence (parallel)
 - `documentation`, `demo-recording`, `review-branch`

---

### 1. Contract surface

#### kernel-contracts
- **Goal:** put the slice-crossing vocabulary in `kernel/`: `CHECKOUT_FROZEN` and every checkout refusal on `ShoppingException.Error` (`CHECKOUT_NOT_FOUND`, `CHECKOUT_NOT_OPEN`, `INVOICING_DATA_INCOMPLETE`, `DELIVERY_METHOD_UNKNOWN`, `DELIVERY_LOCATION_MISSING`, `DELIVERY_METHOD_NOT_FEASIBLE`, `PRICE_CHANGED`, `PAYMENT_UNAVAILABLE`, `PAYMENT_DECLINED`, `PAYMENT_AMOUNT_MISMATCH`, `FULFILMENT_REFUSED`, `FULFILMENT_UNAVAILABLE`, `CRM_UNAVAILABLE`), plus the `BasketArchive` port and its `ArchivedBasket(basketId, checkoutId, orderedAt)` value. `CHECKOUT_NOT_READY` is **not** a constant: the guard raises no error and the controller renders that body; the reason markers (`INVOICING_NIP_MISSING`, `DELIVERY_NOT_CHOSEN`, …) are wire strings, not enum constants.
- **Executor:** general
- **Docs:** `03-checkout-process.md` RULE-3/11/13; `15-handover-intake.md` §Change list; `09-delivery-methods-policy.md` §Reason codes; `10-checkout-guard.md` §Reason codes; `11-checkout-http-api.md` §Error advice; `docs/arch/microservice-java-spring/{error-handling,code-structure,context-boundaries}.md`; D29, D30
- **IN / OUT:** IN: the element files above; OUT: `services/shopping/src/main/java/shop/shopping/kernel/ShoppingException.java`, `kernel/BasketArchive.java`, `kernel/ArchivedBasket.java`, `src/test/java/shop/shopping/kernel/ShoppingExceptionTest.java`. NOT `basket/**`, NOT `checkout/**`, NOT `BasketErrorAdvice.java` (next node), NOT `AppConfiguration.java`
- **checks:**
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && ./gradlew compileJava`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && ./gradlew test --tests '*ShoppingException*' --tests '*Architecture*'`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && sqt check .`
- **review_prompt:** Review the work in `/Users/michal/workspace/bottega-ai-mind/eval/ecommerce`; do not inspect any other repository; if a premise below is false, say so and stop. Check that every error constant named by elements 03, 09, 10, 11, 12, 13 exists on `ShoppingException.Error` with a message template, that no HTTP type or status appears in `kernel/`, and that `BasketArchive`/`ArchivedBasket` are value-object-only. Report only.

#### basket-archive
- **Goal:** implement `BasketArchive` in the basket slice — `archive(ArchivedBasket)` transitions the customer's active basket to `archived`, persists it, refreshes the projection row, and answers `true` when it archived it / `false` when it already was (RULE-11, Q-03-5); the aggregate op accepts the already-archived case as that `false`, without inventing a second state.
- **Executor:** general
- **Docs:** `03-checkout-process.md` RULE-11; `15-handover-intake.md` T7/T8; D23; basket `02-basket.md` (aggregate), `07-basket-http-api.md` (projection); `docs/arch/microservice-java-spring/{domain-model-aggregate,persistence-adapters,ports}.md`
- **IN / OUT:** IN: `kernel/BasketArchive`, `kernel/ArchivedBasket`; OUT: `basket/Basket.java`, `basket/BasketEditor.java`, `basket/BasketRepository.java`, `basket/DocumentBasketRepository.java`, `basket/BasketsProjection.java`, `basket/BasketConfiguration.java`, `src/test/java/shop/shopping/basket/{BasketEditorTest,BasketArchiveTest,BasketsProjectionTest}.java`. NOT `kernel/**` (previous node), NOT `checkout/**`, NOT `BasketErrorAdvice.java`
- **checks:**
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && ./gradlew test --tests '*Basket*' --tests '*Architecture*'`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && sqt check .`
- **review_prompt:** Review the work in `/Users/michal/workspace/bottega-ai-mind/eval/ecommerce`; do not inspect any other repository; if a premise below is false, say so and stop. Check the archive transition against element 03 RULE-11 and element 15 T7/T8: one terminal state, no second write model, projection refreshed in the same transaction, no checkout type named by the basket slice. Report only.

#### error-contract
- **Goal:** widen the one error advice for the checkout vocabulary — status mapping for every new constant, the refusal body fields (`reasons[]`, `missing[]`, `difference`, `confirmed`/`total`, `code`, `revision`/`heldRevision`), `CHECKOUT_FROZEN` → `422` on the basket route, and amend the two already-implemented basket spec files (D30/D48).
- **Executor:** general
- **Docs:** `11-checkout-http-api.md` §Error advice + status tables; `15-handover-intake.md` §Change list; `docs/specs/basket/09-checkout-handover.md:55`, `docs/specs/basket/07-basket-http-api.md` 422 list; D29, D30, D37, D38, D48; `docs/arch/microservice-java-spring/{error-handling,http-adapter}.md`
- **IN / OUT:** IN: `kernel/ShoppingException`; OUT: `services/shopping/src/main/java/shop/shopping/BasketErrorAdvice.java`, `src/test/java/shop/shopping/BasketErrorAdviceTest.java`, `src/test/java/shop/shopping/basket/BasketCheckoutControllerTest.java`, `docs/specs/basket/09-checkout-handover.md`, `docs/specs/basket/07-basket-http-api.md`. NOT `kernel/**`, NOT `AppConfiguration.java`, NOT `checkout/**`
- **checks:**
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && ./gradlew test --tests '*BasketErrorAdvice*' --tests '*BasketCheckoutController*'`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce && grep -q 'CHECKOUT_FROZEN' docs/specs/basket/09-checkout-handover.md`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && sqt check .`
- **review_prompt:** Review the work in `/Users/michal/workspace/bottega-ai-mind/eval/ecommerce`; do not inspect any other repository; if a premise below is false, say so and stop. Check every status in element 11's tables against the advice, that the refusal bodies carry exactly the named fields, that `CHECKOUT_FROZEN` reaches `PATCH /baskets/{basketId}/checkout` as `422` with the same envelope as `BASKET_INACTIVE`, and that the two basket spec edits change no behaviour beyond that row. Report only.

### 2. Checkout core

#### checkout-process
- **Goal:** the aggregate and its persistence — `CheckoutProcess` with `open → confirmed → ordered` and the single `confirmed → open` back-edge, `Recipient`/`DeliveryChoice` value objects, the repository port + document adapter, `LastRecipientStore` (written at `ordered`, D42), two Liquibase changesets, the slice's `application.yml` block and `package-info`.
- **Executor:** general
- **Docs:** `03-checkout-process.md` (all RULEs, both instances, §Failure outcomes); `05-recipient.md` RULE-1…8; `15-handover-intake.md` §Change list, T1/T5/T6/T8/T9; `06-order.md` RULE-11; `11-checkout-http-api.md` §4; D25, D27, D29, D38, D42; `docs/arch/microservice-java-spring/{domain-model-aggregate,domain-model-value-object,persistence-adapters,ports,code-structure}.md`
- **IN / OUT:** IN: `kernel/**`; OUT: `services/shopping/src/main/java/shop/shopping/checkout/{CheckoutProcess,Recipient,RecipientAddress,DeliveryChoice,CheckoutProcessRepository,DocumentCheckoutProcessRepository,LastRecipientStore,DocumentLastRecipientStore}.java`, `checkout/package-info.java`, `src/main/resources/application.yml` (one `checkout:` block: delivery catalogue D47, payment method-code, fixture faults D46, fulfilment timeouts), `src/main/resources/db/changelog/0003-checkout-process.yaml`, `0004-last-recipient.yaml`, `src/main/resources/db/db.changelog.yaml`, `src/main/java/shop/shopping/checkout/.sqt.yaml`, `src/test/java/shop/shopping/checkout/{CheckoutProcessTest,DocumentCheckoutProcessRepositoryTest}.java`. NOT `CheckoutService.java` (next node), NOT any port/fixture of another node
- **checks:**
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && ./gradlew test --tests '*CheckoutProcess*' --tests '*DocumentCheckoutProcess*' --tests '*Architecture*'`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && ! grep -q verdict src/main/resources/db/changelog/*checkout*`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && sqt check .`
- **review_prompt:** Review the work in `/Users/michal/workspace/bottega-ai-mind/eval/ecommerce`; do not inspect any other repository; if a premise below is false, say so and stop. Check the aggregate against element 03: closed state set, freeze point after payment, one back-edge only, no stored guard verdict (DoD28), optimistic lock, `last_recipient` written at `ordered` only; check the changesets for the columns element 15 names and nothing more. Report only.

#### delivery-catalogue
- **Goal:** the configured, version-free delivery catalogue behind a read port — `DeliveryMethod(code, name, kind, price, listPrice, enabled, promise, eligibility)`, `ConfiguredDeliveryMethods` bound to configuration, shipped with the two enabled entries (D47).
- **Executor:** general
- **Docs:** `04-delivery-method.md` (all RULEs, instances A/B); `11-checkout-http-api.md` §1 `deliveryOptions[]`; D3, D16, D21, D26, D32, D47; `docs/arch/microservice-java-spring/{domain-model-policy,ports}.md`
- **IN / OUT:** IN: `kernel/Money`; OUT: `checkout/{DeliveryMethods,DeliveryMethod,DeliveryMethodKind,DeliveryMethodProperties,ConfiguredDeliveryMethods}.java`, `src/test/java/shop/shopping/checkout/DeliveryMethodsTest.java`, `checkout/DeliveryMethodProperties` only (the `checkout:` block is owned by `checkout-process`). NOT `application.yml`, NOT `CheckoutProcess.java`, NOT the policy
- **checks:**
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && ./gradlew test --tests '*DeliveryMethods*'`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && sqt check .`
- **review_prompt:** Review the work in `/Users/michal/workspace/bottega-ai-mind/eval/ecommerce`; do not inspect any other repository; if a premise below is false, say so and stop. Check element 04's rules: two configured amounts never computed, `kind` drives location, unknown/disabled refused not defaulted, no method pre-selected, no version/freeze, and exactly the two shipped entries. Report only.

#### payment-confirmation
- **Goal:** the `PaymentConfirmations` port with a deterministic fixture — `PaymentRequest(checkoutId, amount, currency)` in, `PaymentConfirmation(id, method, amount)` out; three failure modes (unavailable, declined, mismatched amount) driven by configuration, never fabricated; `id` derived from `checkoutId`, `method` from configuration, exact `long` equality (D28).
- **Executor:** general
- **Docs:** `07-payment-confirmation.md` (RULE-1…8, instances A/B, Q-07-2/Q-07-3); `11-checkout-http-api.md` §4 step 5; D15, D22, D28, D36, D46; `docs/arch/microservice-java-spring/{ports,domain-model-policy,infrastructure-json}.md`
- **IN / OUT:** IN: `kernel/Money`; OUT: `checkout/{PaymentConfirmations,PaymentRequest,PaymentConfirmation,FixturePaymentConfirmations}.java`, `src/test/java/shop/shopping/checkout/PaymentConfirmationTest.java`. NOT `application.yml`, NOT the confirm orchestration (HTTP API node)
- **checks:**
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && ./gradlew test --tests '*PaymentConfirmation*'`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && sqt check .`
- **review_prompt:** Review the work in `/Users/michal/workspace/bottega-ai-mind/eval/ecommerce`; do not inspect any other repository; if a premise below is false, say so and stop. Check that the port takes exactly the three request members, that determinism holds (same input → same output), that the three failure modes are configuration-driven and distinct, and that no rounding or tolerance enters the amount comparison. Report only.

#### offer-price-read
- **Goal:** the slice's own `OfferSnapshotRead` port and fixture — one batched read, `OfferSnapshot(offerId, productNumber?, name?, currentPrice?, discount?, availability, readAt?)` — the pair and the instant absent together on a failed read (D52), omitted ids and read failures distinguished, `catalog: price-changed` / `catalog: unavailable` faults by configuration (D46), the fixture's seeds a constructor parameter (D53).
- **Executor:** general
- **Docs:** `14-offer-price-read.md` (§Port, failure table, Q20/Q21/D39); `08-checkout-repricing.md` RULE-3/4/B-1…B-4; `10-checkout-guard.md` C5; D39, D46; `docs/arch/microservice-java-spring/{ports,domain-model-policy}.md`
- **IN / OUT:** IN: `kernel/{Money,Availability,Handover}`; OUT: `checkout/{OfferSnapshotRead,OfferSnapshot,FixtureOfferSnapshotRead,OfferSnapshotReadConfiguration}.java`, `src/test/java/shop/shopping/checkout/OfferSnapshotReadTest.java`. NOT `application.yml`, NOT the repricing calculation
- **checks:**
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && ./gradlew test --tests '*OfferSnapshot*'`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && sqt check .`
- **review_prompt:** Review the work in `/Users/michal/workspace/bottega-ai-mind/eval/ecommerce`; do not inspect any other repository; if a premise below is false, say so and stop. Check the port names `productNumber` (D39), that one call serves all ids, that an omitted id becomes `removed`/`unavailable` and a failed read becomes `stale` with `readAt` absent, and that no exception escapes the adapter. Report only.

#### crm-customer-data
- **Goal:** the `CustomerData` port with `getCustomerData`, `updateCustomerData`, `ordered` and a fixture — customer `C-42`/`C-43`, four-component address (D40), `crm: unavailable` fault (D46); best-effort: `CRM_UNAVAILABLE` never reaches the wire and never blocks a checkout.
- **Executor:** general
- **Docs:** `13-crm-customer-data.md` (§Port, failure rows, Q18/Q19); `15-handover-intake.md` T8; `05-recipient.md` RULE-1; D11, D14, D40, D46; `docs/arch/microservice-java-spring/{ports,context-boundaries}.md`
- **IN / OUT:** IN: `kernel/Money`; OUT: `checkout/{CustomerData,CustomerProfile,Contact,OrderedOrder,FixtureCustomerData}.java`, `src/test/java/shop/shopping/checkout/CustomerDataTest.java`. NOT `application.yml`, NOT `LastRecipientStore` (owned by `checkout-process`)
- **checks:**
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && ./gradlew test --tests '*CustomerData*'`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && sqt check .`
- **review_prompt:** Review the work in `/Users/michal/workspace/bottega-ai-mind/eval/ecommerce`; do not inspect any other repository; if a premise below is false, say so and stop. Check the three operations and their value shapes against element 13, that invoicing fields never travel to the CRM (D12), that `total` is the only money value, and that every failure row keeps going rather than blocking. Report only.

### 3. Intake

#### checkout-intake
- **Goal:** replace the in-memory map with the durable receiver — load or create the row by `basketId`, keep the stale refusal and digest replay, add `CHECKOUT_FROZEN` for `confirmed`/`ordered`, mint `CO-<8hex>` once, write in the same transaction as the receipt, and archive the basket on `ordered` through `BasketArchive`.
- **Executor:** general
- **Docs:** `15-handover-intake.md` (T1–T9, §Invariants); `03-checkout-process.md` RULE-1…4/11/13; basket `09-checkout-handover.md`; D23, D29, D30, D41, D42; `docs/arch/microservice-java-spring/{persistence-adapters,ports}.md`
- **IN / OUT:** IN: `CheckoutProcess`, `BasketArchive`, `kernel/CheckoutHandovers`; OUT: `services/shopping/src/main/java/shop/shopping/checkout/CheckoutService.java`, `src/test/java/shop/shopping/checkout/CheckoutServiceTest.java`, and `src/test/java/shop/shopping/basket/BasketHandoverTest.java` if the fake needs the new refusal. NOT `BasketErrorAdvice.java`, NOT `AppConfiguration.java`, NOT the aggregate
- **checks:**
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && ./gradlew test --tests '*CheckoutService*' --tests '*BasketHandover*' --tests '*Architecture*'`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && sqt check .`
- **review_prompt:** Review the work in `/Users/michal/workspace/bottega-ai-mind/eval/ecommerce`; do not inspect any other repository; if a premise below is false, say so and stop. Check T1–T9 one by one: no second checkout per basket, digest replay writes nothing, stale refusal leaves a byte-identical row, restart keeps `checkoutId`, `CHECKOUT_FROZEN` leaves the row byte-identical, archive happens only on `ordered`. Report only.

### 4. Calculations and decisions

#### checkout-repricing
- **Goal:** `CheckoutRepricing` — re-price the handover against the offer read, per-line `repriced|stale|unavailable`, `repricedTotals` and the three-part signed `difference`, delivery replaced by the chosen method's price (D16), rounding only at render, `blocked` naming unavailable lines.
- **Executor:** general
- **Docs:** `08-checkout-repricing.md` (RP1–RP9, B-1…B-4, RULE-1…6); `03-checkout-process.md` RULE-5; `14-offer-price-read.md` §Port; D16, D31, D32; `docs/arch/microservice-java-spring/{domain-model-policy,domain-model-value-object}.md`
- **IN / OUT:** IN: `OfferSnapshotRead`, `DeliveryMethods`, `kernel/Handover`; OUT: `checkout/{CheckoutRepricing,RepricedLine,Repricing,Difference,DifferenceDirection}.java`, `src/test/java/shop/shopping/checkout/CheckoutRepricingTest.java` (RP1–RP9 as a table test, DoD24). NOT `CheckoutProcess.java`, NOT the guard
- **checks:**
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && ./gradlew test --tests '*CheckoutRepricing*'`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && sqt check .`
- **review_prompt:** Review the work in `/Users/michal/workspace/bottega-ai-mind/eval/ecommerce`; do not inspect any other repository; if a premise below is false, say so and stop. Check every RP1–RP9 row against element 08 (inputs, `currentPrice`, `lineTotal`, `productValue`, `delivery`, `total`, three `difference` parts), the three blocked states, the never-negative amount rule, and that the handover price is never overwritten. Report only.

#### delivery-methods-policy
- **Goal:** the `DeliveryMethodsPolicy` decision with its configured fixture — first-match M1→M2→M3→M4→M5 verdicts (`METHOD_UNKNOWN`, `CONTENT_NOT_ELIGIBLE`, `LOCATION_REQUIRED`, feasible), catalogue order preserved, requested-but-unoffered code appended last, shipped config with `eligibility.content: []` (Q10).
- **Executor:** general
- **Docs:** `09-delivery-methods-policy.md` (I1–I12, M1–M5, §Interface); `04-delivery-method.md` RULE-5/7; `10-checkout-guard.md` C2; D3, D4, D10, D21; `docs/arch/microservice-java-spring/domain-model-policy.md`
- **IN / OUT:** IN: `DeliveryMethods`, `kernel/Handover`; OUT: `checkout/{DeliveryMethodsPolicy,MethodVerdict,MethodVerdicts,FixtureDeliveryMethodsPolicy}.java`, `src/test/java/shop/shopping/checkout/DeliveryMethodsPolicyTest.java` (I1–I12, DoD25). NOT `CheckoutGuard.java`, NOT `application.yml`
- **checks:**
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && ./gradlew test --tests '*DeliveryMethodsPolicy*'`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && sqt check .`
- **review_prompt:** Review the work in `/Users/michal/workspace/bottega-ai-mind/eval/ecommerce`; do not inspect any other repository; if a premise below is false, say so and stop. Check I1–I12 verdict by verdict and reason code, the M1→M5 precedence, that no money crosses, that the same content and config always give the same feasible set, and that the shipped configuration excludes nothing. Report only.

#### order-composition
- **Goal:** `Order` and its `checkout-order/v1` identity — the immutable, money-free document (`lines` sorted ascending by `productNumber`, `delivery`, `payment`, `invoicing`, `placedAt`), `orderHash` minted once and stored with `placedAt`, DoD27's same-content/same-instant determinism.
- **Executor:** general
- **Docs:** `06-order.md` (RULE-1…12, field mapping, failure table); `12-order-handover.md` §`orderHash`; `03-checkout-process.md` RULE-12; `05-recipient.md` §Mapping; `11-checkout-http-api.md` §4 step 6; D22, D38; `docs/arch/microservice-java-spring/{domain-model-value-object,domain-model-aggregate}.md`
- **IN / OUT:** IN: `CheckoutProcess`, `Recipient`, `DeliveryChoice`, `PaymentConfirmation`, `RepricedLine`; OUT: `checkout/{Order,OrderLine,OrderDelivery,OrderLocation,OrderPayment,OrderInvoicing,OrderComposition}.java`, `src/test/java/shop/shopping/checkout/{OrderCompositionTest,OrderHashTest}.java` (DoD27). NOT `OrderIntake.java`, NOT the HTTP adapter
- **checks:**
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && ./gradlew test --tests '*OrderComposition*' --tests '*OrderHash*'`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && sqt check .`
- **review_prompt:** Review the work in `/Users/michal/workspace/bottega-ai-mind/eval/ecommerce`; do not inspect any other repository; if a premise below is false, say so and stop. Check the canonical form (`checkout-order/v1`, component encoding, line order, `nip` only when invoicing), that no money, seller or checkout identity crosses, that completeness is refused before the call, and that the same content and `placedAt` always hash the same. Report only.

### 5. Guard

#### checkout-guard
- **Goal:** the terminal decision — C1…C5 evaluated without short-circuit over the applicable set, ordered `reasons[]`, `missing[]` as element 11 payload paths (nested, D50), deterministic on the same state, no mutation, no payment field.
- **Executor:** general
- **Docs:** `10-checkout-guard.md` (G1–G16, C1–C5, §Reason codes); `08-checkout-repricing.md` RULE-3/4; `09-delivery-methods-policy.md`; `05-recipient.md` RULE-2…6; `11-checkout-http-api.md` §Guard reason codes; D37, D49, D50; `docs/arch/microservice-java-spring/domain-model-policy.md`
- **IN / OUT:** IN: `Repricing`/`RepricedLine`, `MethodVerdicts`, `Recipient`; OUT: `checkout/{CheckoutGuard,GuardVerdict,GuardReason}.java`, `src/test/java/shop/shopping/checkout/CheckoutGuardTest.java` (G1–G16, DoD26). NOT `CheckoutController.java`
- **checks:**
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && ./gradlew test --tests '*CheckoutGuard*'`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && sqt check .`
- **review_prompt:** Review the work in `/Users/michal/workspace/bottega-ai-mind/eval/ecommerce`; do not inspect any other repository; if a premise below is false, say so and stop. Check G1–G16 row by row (ready and the exact ordered `reasons[]`/`missing[]`), that C2 applies only when a delivery is chosen, that `stale` with identifiers passes while `unavailable` refuses, and that the verdict is computed and never stored. Report only.

### 6. Handover

#### order-handover
- **Goal:** `OrderIntake` port + the fulfilment HTTP adapter — `POST /orders` with a client-credentials `SCOPE_shopping-service` token (D45, realm flag flipped), the D38 split (definite `4xx` → `open` + cleared order columns, `5xx`/timeout/`401`/`403` → stays `confirmed`), byte-identical retry, configured timeouts, no in-request retry.
- **Executor:** general
- **Docs:** `12-order-handover.md` (§Answers, §Idempotency, §Obtaining the scope, Q13); `15-handover-intake.md` T9; `03-checkout-process.md` RULE-13; `11-checkout-http-api.md` status table; `docs/specs/fulfillment/11-fulfillment-http-api.md:65`, `12-order-handover.md`; D38, D45; `docs/arch/microservice-java-spring/{ports,http-adapter,security}.md`
- **IN / OUT:** IN: `Order`, `CheckoutProcessRepository`, `ShoppingException`; OUT: `checkout/{OrderIntake,Intake,FulfilmentOrderIntake,ServiceToken}.java`, `services/shopping/src/test/resources/shopping-realm.json` (`serviceAccountsEnabled: true` on `shopping-service-client`), `src/test/java/shop/shopping/checkout/{OrderIntakeTest,FulfilmentOrderIntakeTest}.java`, `e2e/` fixture if needed. NOT `BasketErrorAdvice.java`, NOT `CheckoutController.java`
- **checks:**
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && ./gradlew test --tests '*OrderIntake*' --tests '*Fulfilment*'`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce && python3 -c "import json;d=json.load(open('services/shopping/src/test/resources/shopping-realm.json'));c=[c for c in d['clients'] if c['clientId']=='shopping-service-client'][0];assert c['serviceAccountsEnabled'] is True and c['directAccessGrantsEnabled'] is True"`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && sqt check .`
- **review_prompt:** Review the work in `/Users/michal/workspace/bottega-ai-mind/eval/ecommerce`; do not inspect any other repository; if a premise below is false, say so and stop. Check the answer matrix answer by answer (201, 200 duplicate, 422/409/other 4xx, 401/403, timeout, 5xx), that a definite refusal clears exactly four columns and keeps recipient/delivery/payment, that a retry re-sends the stored body byte for byte, and that no HTTP type leaves the adapter. Report only.

### 7. HTTP API

#### checkout-http-api
- **Goal:** the four routes and their one view model — `GET /checkouts/{basketId}`, `PATCH …/delivery`, `PATCH …/recipient`, `POST …/confirmation`; the ordered 7-step confirm with the freeze after step 5; ownership → `404`; `SCOPE_customer` matchers appended to the existing matrix; every refusal from element 11's tables.
- **Executor:** general
- **Docs:** `11-checkout-http-api.md` (all four sections, status tables, §Idempotency); `01-checkout-view.md` §Wire; `02-order-confirmation.md` VIEW-17…25; `03-checkout-process.md` RULE-9/12/13; `10-checkout-guard.md`; `12-order-handover.md` §Answers; D21, D25, D27, D34, D35, D38, D49, D50; `docs/arch/microservice-java-spring/{http-adapter,security,error-handling}.md`
- **IN / OUT:** IN: `CheckoutService`, `CheckoutGuard`, `CheckoutRepricing`, `PaymentConfirmations`, `OrderIntake`, `OrderComposition`, `CustomerData`; OUT: `checkout/{CheckoutController,CheckoutView,CheckoutLines,CheckoutTotals,CheckoutDeliveryView,CheckoutRecipientView,CheckoutOrderView,CheckoutGuardView,ChooseDelivery,SaveRecipient,ConfirmCheckout}.java`, `services/shopping/src/main/java/shop/shopping/AppConfiguration.java` (four matchers), `src/test/java/shop/shopping/checkout/{CheckoutControllerTest,CheckoutConfirmTest,CheckoutOwnershipTest}.java`, `src/test/java/shop/shopping/checkout/CheckoutRestartTest.java` (DoD29/30), `CheckoutConcurrencyTest` (DoD34). NOT `BasketErrorAdvice.java` (previous node), NOT the aggregates/ports
- **checks:**
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && ./gradlew test --tests '*CheckoutController*' --tests '*CheckoutConfirm*' --tests '*CheckoutOwnership*' --tests '*CheckoutRestart*' --tests '*CheckoutConcurrency*' --tests '*Architecture*'`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && sqt check .`
- **review_prompt:** Review the work in `/Users/michal/workspace/bottega-ai-mind/eval/ecommerce`; do not inspect any other repository; if a premise below is false, say so and stop. Check the four routes against element 11's JSON, the 7-step order and the freeze point, the `200 duplicate` replay (never a second order, never a second fulfilment call), ownership answering `404` not `403`, the read-only shape on `confirmed`/`ordered`, and that every added matcher demands `SCOPE_customer` above `denyAll`. Report only.

### 8. Contract on the cluster

#### prove-harness
- **Goal:** the service-side runner for the 24-step contract — `prototypes/prove-local.sh` (cluster verdict, port 8082, token mint through `run-apps auth`, variable-tier assertion, both route probes, `--dry-run`), `prototypes/prove.yaml` env for the cluster, `services/shopping/scripts/prove-checkout.sh`, and the k8s overlay values for the fault profiles (D46).
- **Executor:** general
- **Docs:** `11-checkout-http-api.md` §Spec artifact and §"What the scenario proves"; `prototypes/checkout-api.prove.md`; the basket precedent `docs/specs/basket/prototypes/prove-local.sh`; D46
- **IN / OUT:** IN: `docs/specs/checkout/prototypes/{checkout-api.prove.md,prove.yaml}`, `.agents/skills/run-apps/{SKILL.md,scripts/run-apps}`; OUT: `docs/specs/checkout/prototypes/prove-local.sh`, `prototypes/prove.yaml`, `services/shopping/scripts/prove-checkout.sh`, `services/shopping/k8s/overlays/k3d/` fault-profile patches, `services/shopping/AGENTS.md` (gate row). NOT the scenario document (`checkout-api.prove.md` is the spec), NOT service code
- **checks:**
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/docs/specs/checkout && prove validate prototypes/checkout-api.prove.md`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/docs/specs/checkout && prove explain prototypes/checkout-api.prove.md --config prototypes/prove.yaml --format json | python3 -c "import json,sys;d=json.load(sys.stdin);assert d['status']=='success' and len(d['data']['files'][0]['steps'])==24"`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce && bash -n docs/specs/checkout/prototypes/prove-local.sh && test -x docs/specs/checkout/prototypes/prove-local.sh`
- **review_prompt:** Review the work in `/Users/michal/workspace/bottega-ai-mind/eval/ecommerce`; do not inspect any other repository; if a premise below is false, say so and stop. Check the runner against the basket precedent and element 11: every environment value travels as `--var`, the variable tiers are asserted, no secret is typed, the target is 8082, and the fault profiles change only fixture properties. Report only.

#### prove-contract
- **Goal:** run the 24-step contract against a GREEN local k3s cluster and make it pass — including the fault-profile runs for the refusals the single run cannot reach (payment trio, `PRICE_CHANGED`, `DELIVERY_METHOD_NOT_FEASIBLE`).
- **Executor:** general
- **Docs:** `11-checkout-http-api.md` §Spec artifact; `prototypes/checkout-api.prove.md`; the DoD's contract rows (DoD6–DoD23)
- **IN / OUT:** IN: the runner, the deployed service, `run-apps`; OUT: defect fixes inside `services/shopping/{src,scripts,k8s}`, `docs/specs/checkout/prototypes/prove-local.sh`, and a run log in the node's report. NOT the spec
- **checks:**
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/docs/specs/checkout && bash prototypes/prove-local.sh`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && ./gradlew test`
- **review_prompt:** Review the work in `/Users/michal/workspace/bottega-ai-mind/eval/ecommerce`; do not inspect any other repository; if a premise below is false, say so and stop. Compare the observed run with `prototypes/checkout-api.prove.md` step by step; report every step whose golden was weakened, skipped or edited to pass, and every refusal the run did not assert. Report only.

#### service-gates
- **Goal:** close the build-side gates on the finished branch — full `./gradlew build` (JaCoCo 80 % INSTRUCTION, SpotBugs, ArchUnit six factories + slice isolation), `sqt check`, the prototype gates (DoD4/5), and the offline prove gates (DoD2/3).
- **Executor:** general
- **Docs:** `index.md` §Prove Definition of Done (DoD2–DoD5, DoD35–DoD37); `docs/arch/microservice-java-spring/{index,arch-unit,testing}.md`; `11-checkout-http-api.md` §Spec artifact
- **IN / OUT:** IN: the whole branch; OUT: the smallest fixes that make the gates pass, plus coverage of the new slice where JaCoCo falls short. NOT gate thresholds (never lowered, `docs/arch/.../index.md` golden rule)
- **checks:**
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && ./gradlew build`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/services/shopping && sqt check .`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/docs/specs/checkout && prove validate prototypes/checkout-api.prove.md`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/docs/specs/checkout/prototypes/.storybook && npm run build-storybook && python3 -c "import json;d=json.load(open('storybook-static/index.json'));assert len(d['entries'])==7"`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/docs/specs/checkout/prototypes/.storybook && bash -c 'python3 -m http.server 6021 --directory storybook-static >/dev/null 2>&1 & pid=$!; for i in $(seq 50); do curl -sf -o /dev/null http://127.0.0.1:6021/index.json && break; sleep 0.2; done; node verify-storybook.frames.cjs http://127.0.0.1:6021 --flow flows.json; rc=$?; kill $pid; exit $rc'`
- **review_prompt:** Review the work in `/Users/michal/workspace/bottega-ai-mind/eval/ecommerce`; do not inspect any other repository; if a premise below is false, say so and stop. Check that no gate threshold, exclusion, coverage figure or ArchUnit rule was weakened to pass, that the new slice carries its own `.sqt.yaml` without loosening the cascade, and that the two basket-slice isolation directions (basket ⇄ checkout) are both still asserted. Report only.

### 9. Prove of done

#### prove-dod
- **Goal:** execute all 45 rows of `index.md` §Prove Definition of Done and record each row's command, observation and verdict in `docs/specs/checkout/prove-of-done.md`.
- **Executor:** general
- **Docs:** `index.md` §Prove Definition of Done (DoD1–DoD43 with 22a/b/c); the element scenario tables it cites (RP1–RP9, I1–I12, G1–G16)
- **IN / OUT:** IN: the finished branch, the cluster, the runner; OUT: `docs/specs/checkout/prove-of-done.md` (row → command → observed → PASS/FAIL) and defect fixes the rows expose. NOT the spec
- **checks:**
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce && test -f docs/specs/checkout/prove-of-done.md`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce && test "$(grep -c '^| DoD' docs/specs/checkout/prove-of-done.md)" -ge 45`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce && ! grep -q '| FAIL |' docs/specs/checkout/prove-of-done.md`
- **review_prompt:** Review the work in `/Users/michal/workspace/bottega-ai-mind/eval/ecommerce`; do not inspect any other repository; if a premise below is false, say so and stop. Check `docs/specs/checkout/prove-of-done.md` against all 45 DoD rows: every row executed, an observed value that is not a restatement of the expectation, FAIL rows either absent or named as gaps, and no row marked PASS by an `exists`-style assertion where the DoD requires a value. Report only.

### 10. Evidence

#### documentation
- **Goal:** regenerate the shopping docset for the checkout slice with the `add-docs` skill — system, integrator, operations and business documents plus the generated chapters — so `docs/shopping/**` and `docs/generated/shopping/**` describe the four new routes, the two new tables, the four ports and the frozen/archived lifecycle.
- **Executor:** general
- **Docs:** `docs/specs/checkout/*`; `docs/scripts/README.md`; `docs/scripts/config.shopping.json`; the existing `docs/shopping/**`
- **IN / OUT:** IN: the finished code + the spec; OUT: `docs/shopping/{system,integrator,runbook,business,gaps}/*.md`, `docs/shopping/diagrams/*.mmd`, `docs/generated/shopping/{data,chapters,diagrams}/**`, `docs/templates-shopping/**` if a new segment is needed, `docs/*shopping*.qmd`. NOT `services/**` (defect fixes go to their own node), NOT `docs/specs/**`
- **checks:**
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce && DOCS_CONFIG=docs/scripts/config.shopping.json python3 docs/scripts/extract-data.py --check`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce && DOCS_CONFIG=docs/scripts/config.shopping.json python3 docs/scripts/docs-gate.py --fast`
- **review_prompt:** Review the work in `/Users/michal/workspace/bottega-ai-mind/eval/ecommerce`; do not inspect any other repository; if a premise below is false, say so and stop. Check that every claim in the regenerated shopping docset is traceable to an evidence `path:line` that still exists, that the four checkout routes and both tables appear, that no basket-only statement survived unchanged, and that no generated chapter was hand-edited. Report only.

#### demo-recording
- **Goal:** record a chaptered demo of the finished checkout from the DoD rows (apply the `demo` skill: scenarios → publish → one video → chapters), then attach the video + URL to spec ticket #102.
- **Executor:** general
- **Docs:** `index.md` §Prove Definition of Done (the scenarios come from DoD6–DoD23, DoD29–DoD34); the `demo` skill
- **IN / OUT:** IN: the running service on the cluster (`http://127.0.0.1:8082` or a published URL); OUT: `demo/checkout/{scenarios.md,record.js,chapters.json,checkout.webm,checkout.chapters.mkv}`; comment on #102 via `software-delivery-platform`
- **checks:**
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce && test -f demo/checkout/scenarios.md && test -f demo/checkout/checkout.chapters.mkv`
  - `cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce && ffprobe -v error -show_entries chapter=start_time,end_time:chapter_tags=title demo/checkout/checkout.chapters.mkv | grep -q 'TAG:title='`
- **review_prompt:** Review the work in `/Users/michal/workspace/bottega-ai-mind/eval/ecommerce`; do not inspect any other repository; if a premise below is false, say so and stop. Check the demo's chapters against the DoD rows it claims to demonstrate: one chapter per scenario, every refusal shown with its status, the order created once and the repeat replay visible. Report only.

#### review-branch
- **Goal:** review the whole `feat/checkout` diff against the spec and the architecture docs; report findings to spec ticket #102 and the plan's Open Topics — do not edit files.
- **Executor:** review
- **Docs:** `docs/specs/checkout/*`; `docs/arch/microservice-java-spring/*`
- **IN / OUT:** IN: the branch diff (merge-base `main` → HEAD) plus the spec; OUT: a findings report (issues · risks · gaps, each with `file:line`)

---

## DoD coverage

| Rows | Owning node(s) |
|---|---|
| DoD1–DoD5 | `service-gates` (artifacts + prototype), `prove-harness` (2/3) |
| DoD6–DoD23 | `prove-contract` (24 steps), `order-handover` (12), `checkout-intake` (15), `error-contract` (13/14/18/20) |
| DoD22a–c, DoD31–DoD33 | `payment-confirmation`, `offer-price-read`, `crm-customer-data`, `order-handover` (fault profiles, D46) |
| DoD24–DoD27 | `checkout-repricing`, `delivery-methods-policy`, `checkout-guard`, `order-composition` (table tests) |
| DoD28 | `checkout-process` (no verdict column) |
| DoD29–DoD30, DoD34 | `checkout-http-api` (Testcontainers restart + concurrency) |
| DoD35–DoD37 | `service-gates` |
| DoD38–DoD43 | `prove-contract` + the owning domain nodes |
| all 45 | `prove-dod` (executes and records) |

## Open Topics

- **Q10 (delivery eligibility) stays open by design.** The shipped policy configures `eligibility.content: []`, so every method is feasible; the exclusion rule waits for real size/weight/category data. `AUTOMAT_PACZKOWY`'s `CONTENT_NOT_ELIGIBLE` is exercised only by the fixture (I9).
- **Q13 is closed by D45 but needs a second consumer.** `serviceAccountsEnabled: true` on `shopping-service-client` must also hold in any other environment that provisions realm `shopping` from a copy of the document; only `services/shopping/src/test/resources/shopping-realm.json` is in scope.
- **`PRICE_CHANGED` cannot be proven in one `prove` run** (Q23, D51): element 08's table test is the proof of the comparison; the fault-profile run proves the wire.
- **Element 01's two extra method rows** (`PUNKT_ODBIORU`, `AUTOMAT_PACZKOWY`) remain prototype-only (D47); a future increment that ships them must rewrite the prove goldens.
- **CRM `ordered`-report failure (Q-02-1)** has no visible effect on the confirmation screen by design (best-effort, element 13); the demo and the docs must not claim otherwise.
- **`paidTotal` on `confirmed`** is the confirmed amount, cleared only by a definite fulfilment refusal (D38); the CRM's `OrderedOrder.total` reads the same value (element 13 Q18).
