## 4 Routine procedures

Six things an operator actually does with this service. Each one names the command and the signal that proves
it worked; none of them needs a rebuild except the first and the last.

### 4.1 Change the basket's offer seed

The seed is the ConfigMap key `offer-fixture.yaml`, not a compiled resource, so a change is a redeploy and not a
rebuild. It feeds the **basket** alone: the three read routes and the checkout read the provider, so changing this
key moves the basket's prices and stock and nothing else.

1. Edit the value of `offer-fixture.yaml` in `k8s/base/configmap.yaml`.
2. Redeploy the manifests and restart the Deployment — the file is mounted, and a mount is read at container
   start.
3. Run the contract: `bash docs/specs/basket/prototypes/prove-local.sh`. Twenty-four of twenty-four steps, or
   the step that moved.

The seed is gated by a test that binds the ConfigMap itself, and the ConfigMap is declared an input of the
test task, so an edited seed re-runs that test on the next build instead of leaving an `UP-TO-DATE` green.
A seed that cannot describe a row — a missing title, picture, price or currency, a stock answer that is
neither `notRead` nor a count, a `fault` nothing implements — stops the pod while the bean is created.

<!-- evidence: services/shopping/docs/offer-fixture.md:11-27, services/shopping/docs/offer-fixture.md:112-119, services/shopping/build.gradle:64-74 -->

One warning that costs an afternoon: the fixture's stock answers are a per-offer queue calibrated to the
contract's steps. A route that starts or stops pulling moves the transition by a step, and the symptom is a
golden mismatch at step 15, not a fixture error. Re-derive the read table in the fixture document before
touching `reads:`.

<!-- evidence: services/shopping/docs/offer-fixture.md:62-80 -->

### 4.2 Rebuild and redeploy after a code change

The image is built by Jib and imported into the cluster's container runtime; the manifests carry no registry
address, and the pull policy is `IfNotPresent`, so an image that was rebuilt but not re-imported is silently
the old one.

```sh
cd services/shopping && ./gradlew jibDockerBuild
```

then import the image and redeploy the overlay. The `dev` overlay sets the pull policy to `Always`, so a
developer's machine does not hit that trap; the base and the `k3d` overlay do not.

<!-- evidence: services/shopping/build.gradle:220-249, services/shopping/k8s/base/deployment.yaml:26-29, services/shopping/k8s/overlays/dev/deployment-patch.yaml:16-18 -->

### 4.3 Migrate the schema

Liquibase runs at start from `db/db.changelog.yaml`, and Hibernate never creates a table on its own. A new
change set therefore arrives with the pod that contains it: no separate migration job exists, and a failed
migration is a pod that does not start. The four included change sets create the basket, its summary, the
checkout and the last-recipient store, in that order.

Two properties follow. A rollback is a change set you write — nothing in the repository reverses one. And a
schema change and the code that needs it ship together, so a rolling deployment would briefly run old code
against a new schema; with one replica there is no rolling window, only a restart.

<!-- evidence: services/shopping/src/main/resources/application.yml:14-20, services/shopping/src/main/resources/db/db.changelog.yaml:29-44, services/shopping/k8s/base/deployment.yaml:7-8 -->

### 4.4 Turn one fault on, run the rows that need it, turn it off

Every refusal a deployed service cannot reach by itself — a failed offer read, a moved price, a declined
payment, a CRM outage, an excluded delivery method — is a **configuration value of a fixture adapter**, never
code, an image or a second manifest. One strategic-merge patch per profile lives in
`k8s/overlays/k3d/faults/`, and each changes one `env` entry.

```sh
kubectl --kubeconfig .agents/runtime/kubeconfig-shop.yaml -n shopping patch deploy/shopping \
    --type=strategic --patch-file services/shopping/k8s/overlays/k3d/faults/payment-declined.yaml
kubectl --kubeconfig .agents/runtime/kubeconfig-shop.yaml -n shopping rollout status deploy/shopping
```

**The revert is a removal by name, not a re-apply.** The applied overlay was merged client-side, so an `env`
entry added out of band is in neither the last-applied configuration nor the overlay and survives a redeploy:

```sh
kubectl --kubeconfig .agents/runtime/kubeconfig-shop.yaml -n shopping set env deploy/shopping \
    SHOPPING_CHECKOUT_PAYMENT_FAULT-
```

The four names that can be left behind are `SHOPPING_CHECKOUT_PAYMENT_FAULT`,
`SHOPPING_CHECKOUT_CATALOGUE_FAULT`, `SHOPPING_CHECKOUT_CRM_FAULT` and `SPRING_APPLICATION_JSON` — the last
because the delivery-policy exclusion is a map key and cannot travel through an environment-variable name.
Two faults live at once and every confirm is refused for a reason nobody is looking for.

<!-- evidence: services/shopping/k8s/overlays/k3d/faults/README.md:3-29, services/shopping/k8s/overlays/k3d/faults/README.md:63-68 -->

### 4.5 Restart it

A restart is `kubectl rollout restart` on the Deployment, or deleting the pod. Three facts make it
uneventful and two make it visible:

- the startup probe gives a cold JVM ten minutes before the liveness probe takes over, so a slow start does
  not restart-loop;
- each aggregate's content is one document per row, so no basket and no checkout is lost;
- the fixture's read counters start over, so a *derived* availability may be re-decided. A run of the basket
  contract that spans a restart is not a contract run;
- the fulfilment token cache is empty again, so the first confirm after a restart mints a token — a token
  endpoint that is down looks like a fulfilment outage until it is not;
- the recipient prefill survives, because it is a row rather than a page: the next checkout of a customer who
  ordered before answers that recipient again.

<!-- evidence: services/shopping/k8s/base/deployment.yaml:145-151, services/shopping/docs/offer-fixture.md:100-110, services/shopping/src/main/java/shop/shopping/checkout/ServiceTokenClient.java:25-28, services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:194-202 -->

### 4.6 Bring up the catalogue provider

`run-apps` builds only Gradle/Jib images and applies only a service's own kustomization, so it has no path for
`mock-provider` — the provider is the one piece an operator brings up by hand, once per cluster, after
`deploy` has created the `shopping` namespace.

1. Build and load the image: `podman build -t mock-provider:local docs/specs/browsing-delivery/prototypes/mock`,
   `podman save` it, and import it into the cluster's runtime — the manifests carry no registry address, so an
   image that was built but not imported is silently the old one.
2. Apply the provider's own manifests and wait for the rollout:
   `kubectl --kubeconfig .agents/runtime/kubeconfig-shop.yaml apply -k <the mock-provider kustomization>` followed
   by `rollout status deploy/mock-provider -n shopping`.
3. Open the host bridge only if the contract document that talks to the provider is part of the run:
   `kubectl … -n shopping port-forward svc/mock-provider 8090:8090`. A route-only browsing run needs no bridge —
   the service reads the provider in-cluster — but it does need the pod `Ready`.
4. Prove it answers: `curl -s localhost:8090/offers/17215270927` returns the offer, and
   `bash docs/specs/browsing-delivery/prototypes/prove-local.sh --dry-run` names any piece still missing instead
   of failing inside step 1.

A re-seeded document needs a `rollout restart` as well: an unchanged image tag and manifest make `apply -k` a
no-op on a resting pod. The runner prints these exact commands when a step finds the provider missing.

<!-- evidence: docs/specs/browsing-delivery/prototypes/prove-local.sh:7-17, docs/specs/browsing-delivery/prototypes/prove-local.sh:40-45, docs/specs/browsing-delivery/prototypes/prove-local.sh:168-186 -->
