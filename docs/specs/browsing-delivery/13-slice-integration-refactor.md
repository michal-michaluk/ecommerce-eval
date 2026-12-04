# 13 — SliceIntegrationRefactor

**Type:** simple change (existing code). **Basis:** D12 — no backward compatibility.

The new model cannot be bolted on: two offer read shapes and one estimate trapped in a slice have to
become one model and one calculation. This element lists the changes and, for each, what breaks.

## Changes

| # | Change | Where | Breaks, by name |
| --- | --- | --- | --- |
| 1 | One offer model replaces `basket/OfferRecord` + `checkout/OfferSnapshot` + `offer/*` drift — **half executed: the model landed, the basket's read did not move (C13)** | `services/shopping/src/main/java/shop/shopping/offer/`, `basket/FixtureOfferCatalog.java`, `checkout/FixtureOfferSnapshotRead.java` | both ports and their fixtures; `OfferIngestionDocumentTest`, `DocumentBasketRepositoryTest` |
| 2 | The estimate leaves `basket/` for the shared `delivery/` package, so all three slices may name it | `basket/BasketDeliveryEstimate.java`, `delivery/Estimate.java` | `BasketDeliveryEstimateTest` (23), `BasketConfigurationTest:76`, `BasketHandoverTest:233,320`, `BasketContentTest:42,63,121`, `BasketControllerTest:99,106`, `BasketSelectionControllerTest:107`, `BasketItemsControllerTest:119`, `ShipmentEstimatesTest`, `HandoverTest:51` |
| 3 | The two fixture offer reads are replaced by one read against element 09 — **not executed for the basket: `basket/OfferCatalog` still reads `OfferRecord` through its own fixture, whose per-read stock answers, whole-read faults and read ledger the provider does not carry (C13)** | `basket/OfferCatalog.java`, `checkout/OfferSnapshotRead.java`, `BasketConfiguration.java:148`, `OfferSnapshotReadConfiguration.java:31` | `basket.offer-fixture` seed in `k8s/base/configmap.yaml:56`, `checkout.catalog.fault` in `application.yml:82` |
| 4 | The estimate's config keys move with the calculation and gain the `delivery-time-configuration` shape | `application.yml:44-47`, `k8s/base/configmap.yaml:41` | `prove-local.sh:234-235` (`est_from`/`est_to`), 13 `deliveryEstimate` goldens in `docs/specs/basket/prototypes/basket-api.prove.md` |
| 5 | Slice-boundary rules gain the browsing slice and lose the "estimate lives in basket" assumption | `ArchitectureTest.java:63-140`, `ArchitectureDescription.java` | every rule field naming `basket`/`checkout` only |

## Rules

| Rule | Statement |
| --- | --- |
| RULE-1 | After the refactor there is **one** type describing an offer read; a second one is the defect this element removes |
| RULE-2 | The calculation is reachable from `basket`, `checkout` and `browsing` only through the shared `delivery/` package — never through a slice |
| RULE-3 | The basket keeps its contract: a customer still sees one estimate per shipment, now computed instead of configured (D22 keeps it per shipment) |
| RULE-4 | Goldens are rewritten in the same change that alters the shape — no window where the spec and the prove files disagree |
| RULE-5 | Nothing here adds messaging: `services/shopping` still has no Kafka (its `AGENTS.md:5-8`) |

## Not this element

The new objects (04–06) and the calculation's rules (07). This element moves and reshapes; it decides
no business rule.
