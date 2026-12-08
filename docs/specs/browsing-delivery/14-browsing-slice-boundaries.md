# 14 — BrowsingSliceBoundaries

**Type:** simple change. **Basis:** D6 — browsing is a slice of `services/shopping`, not a service.

## Changes

| # | Change | Where |
| --- | --- | --- |
| 1 | New package `shop.shopping.browsing` with its own controllers, services and model; every top-level type package-private | `services/shopping/src/main/java/shop/shopping/browsing/` |
| 2 | New `browsing/.sqt.yaml` carrying the four `structure.*` ids the other slices have: `slice-package-private`, `slice-wiring-is-infrastructure`, `slice-model-is-plain-java`, `slice-model-file-is-plain-java` | `browsing/.sqt.yaml`, modelled on `basket/.sqt.yaml:77-101` |
| 3 | New ArchUnit rule fields: adapters, services, model dependencies, isolation, and `browsingDependsOnNoBasketType` / `browsingDependsOnNoCheckoutType` | `ArchitectureTest.java`, `ArchitectureDescription.java` |
| 4 | Error mapping covers the browsing codes only; no second `@RestControllerAdvice` | `BasketErrorAdvice.java` or a renamed advice |
| 5 | The service's own description changes from "basket and checkout slices" to three slices | `services/shopping/AGENTS.md:1` |

## Rules

| Rule | Statement |
| --- | --- |
| RULE-1 | No slice type crosses a slice boundary; the shared packages `offer/`, `delivery/`, `money/`, `customer/`, `error/` are the only crossing |
| RULE-2 | A browsing adapter depends on shared model, its own package and `tools/` — nothing else (same rule shape as `basketAdaptersDependencies`) |
| RULE-3 | `structure.*` checks are added **with** the package: a slice without its `.sqt.yaml` is an unfinished change |
| RULE-4 | Error bodies stay one vocabulary: `{ error: "<CODE>", ... }` — the envelope the basket and checkout steps already assert — with the codes the prove files assert (`OFFER_NOT_FOUND`, `PAGE_OUT_OF_RANGE`, `NO_RESULTS`, `QUERY_REQUIRED`) |
| RULE-5 | One `Clock` bean, one security matrix — the slice adds neither |

## Not this element

The routes (10–12) and their objects (04–06).
