# Fault profiles — one configuration value per run (D46)

D46 makes a fault a **Spring configuration property** of a fixture adapter (`checkout.payment.*`,
`checkout.crm.*`, `checkout.delivery.policy.*`, and `browsing.provider.fault` for the offer read, which
element 13 moved onto the one shared provider adapter), so a profile is a configuration
value on the one Deployment and never code, an image or a second manifest. One file here per profile, a
strategic-merge patch that changes one `env` entry and nothing else; `overlays/k3d` stays the faults-free
deployment.

```sh
# the faults-free deployment run-apps applies (the load restrictor is run-apps' own, `app_manifest`):
kubectl kustomize --load-restrictor LoadRestrictionsNone .agents/skills/run-apps/manifests/shopping |
    kubectl --kubeconfig .agents/runtime/kubeconfig-shop.yaml apply -f -

# one profile, then wait for the rollout it triggers:
kubectl --kubeconfig .agents/runtime/kubeconfig-shop.yaml -n shopping patch deploy/shopping \
    --type=strategic --patch-file services/shopping/k8s/overlays/k3d/faults/payment-declined.yaml
kubectl --kubeconfig .agents/runtime/kubeconfig-shop.yaml -n shopping rollout status deploy/shopping

# the revert — `set env <NAME>-` removes the entry and rolls the pod:
kubectl --kubeconfig .agents/runtime/kubeconfig-shop.yaml -n shopping set env deploy/shopping \
    SHOPPING_CHECKOUT_PAYMENT_FAULT-
```

**Re-applying the overlay is not a revert.** `run-apps` applies with client-side `kubectl apply`, so every
name it owns is merged from `last-applied-configuration`; an `env` entry added out-of-band by `kubectl
patch` is in neither, and stays. After `payment-declined` → `catalogue-unavailable` both faults are live,
and a `SPRING_APPLICATION_JSON` left behind refuses every confirm at step 12. Remove the entry by name
before the next profile — the four names are `SHOPPING_CHECKOUT_PAYMENT_FAULT`,
`BROWSING_PROVIDER_FAULT`, `SHOPPING_CHECKOUT_CRM_FAULT` and `SPRING_APPLICATION_JSON`.

| file | configuration | refusal it is meant to reach |
| --- | --- | --- |
| `payment-unavailable.yaml` | `checkout.payment.fault=unavailable` | `503 PAYMENT_UNAVAILABLE` (element 07, DoD22a) |
| `payment-declined.yaml` | `checkout.payment.fault=declined` | `422 PAYMENT_DECLINED` (DoD22b) |
| `payment-amount-mismatch.yaml` | `checkout.payment.fault=amount-mismatch` | `422 PAYMENT_AMOUNT_MISMATCH` with `confirmed`/`total` (DoD22c) |
| `catalogue-unavailable.yaml` | `browsing.provider.fault=unavailable` | a failed offer read: the provider never answers, no price, no instant, `stale` row (element 14, DoD31) |
| `catalogue-price-changed.yaml` | `browsing.provider.fault=price-changed` | `OF-1001` re-reads at `101,89 zł` → `422 PRICE_CHANGED` (element 08, DoD42, D51) |
| `crm-unavailable.yaml` | `checkout.crm.fault=unavailable` | `CRM_UNAVAILABLE` on all three CRM operations; the request still succeeds (element 13, DoD33) |
| `delivery-excluded.yaml` | `checkout.delivery.policy.fixture.ALLEGRO_ONE_BOX=excluded:CONTENT_NOT_ELIGIBLE` | `422 DELIVERY_METHOD_NOT_FEASIBLE` (element 09 M2, element 11 §2 and §4 C2) |

**No profile has been applied yet.** The last column is a reading of the fixture adapters
(`FixturePaymentConfirmations`, `ProviderFault`, `FixtureCustomerData`,
`FixtureDeliveryMethodsPolicy`) and of the refusal tables, not an observation — `plan.md`'s
`prove-contract` node is the first executor, and it is where each row becomes evidence.

Why a patch file and not a kustomize overlay of its own: kustomize refuses a `resources:` root that
contains the overlay itself, so a `faults/<profile>/kustomization.yaml` under `overlays/k3d` renders
`cycle detected`. `kubectl patch --type=strategic` merges `env` **by name**, so the base Deployment's
datasource, issuer and telemetry entries survive untouched: the render of `overlays/k3d` and the same
render after a patch differ in one entry, which is what makes a profile a configuration change. The
pod's guard rails are restated in every file because a scanner reads a patch as a whole Deployment —
`overlays/k3d/deployment-patch.yaml` pays the same price for the same Trivy checks (KSV-0014/KSV-0118);
`trivy config --severity HIGH,CRITICAL services/shopping/k8s/` is clean with them and reported KSV-0118 on
each profile without.

Two facts about the delivery profile, read from the code rather than assumed:

- **`ALLEGRO_ONE_BOX`, not `AUTOMAT_PACZKOWY`.** `FixtureDeliveryMethodsPolicy.excludedByConfiguration`
  is consulted only for a method the catalogue *offers*, and `application.yml` offers exactly
  `ALLEGRO_ONE_BOX` and `COURIER` (D47); an entry naming any other code is ignored, so excluding
  `AUTOMAT_PACZKOWY` could never answer `DELIVERY_METHOD_NOT_FEASIBLE`. `ALLEGRO_ONE_BOX` is the method
  both the contract's step 12 and element 11's example body name.
- **`SPRING_APPLICATION_JSON`, not an environment variable named after the key.**
  `checkout.delivery.policy.fixture` is a `Map<String, String>` keyed by method code
  (`DeliveryMethodsPolicyConfiguration`), and its exact key spelling cannot reach a map through an
  environment-variable name (see the file's own header). `DeliveryMethodsPolicyTest` drives the same
  binding path with the literal key, which is why the carrier is expected to work — still an argument
  until a profile runs.

D46's own list names `checkout.fulfilment.*` and not `checkout.delivery.policy.*`: the excluded-method
profile is the one switch this set carries that the decision does not enumerate, and it exists because
`422 DELIVERY_METHOD_NOT_FEASIBLE` is reachable no other way (element 09 §The fixture item 3, element 11
§"What the scenario proves"). It belongs in `log.md` as its own row rather than being read into D46.
