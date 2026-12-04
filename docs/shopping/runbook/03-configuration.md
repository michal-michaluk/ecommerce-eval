## 3 Configuration and secrets

Everything the service reads comes from three places: the ConfigMap, two Secrets, and the packaged
`application.yml`. The packaged file states a default for every key that has one, so the ConfigMap is where a
deployment *states* a value rather than where it invents one.

<!-- evidence: services/shopping/k8s/base/configmap.yaml:1-29, services/shopping/src/main/resources/application.yml:28-109 -->

### 3.1 The keys, and what each one changes when it is wrong

Which environment variable reads which ConfigMap key is chapter 2's table, because the Deployment states it
and the extractor reads it. What a table of wiring cannot tell an operator is the symptom, so that is what
this one carries.

| Property | Symptom of a wrong value |
|---|---|
| `basket.currency` | every basket opens in the wrong currency, and every offer in the real one is refused as a mismatch |
| `basket.delivery.rate` | every shipment is priced wrong — and so is every offer page, which charges the same table |
| `basket.delivery.freeWhenSmart` | the SMART channel either pays for delivery or gives it away |
| `browsing.provider.base-url` | the three read routes and every basket answer a dead provider; the packaged default is the local stand-in `127.0.0.1:8090`, which in-cluster is nothing |
| `browsing.provider.fault` | a fault profile left behind makes the provider refuse, never answer or move a price — the three reads and the checkout's re-pricing all read that one adapter |
| `browsing.provider.connect-timeout`, `.read-timeout` | a slow provider turns into a failed read instead of a slow page; neither is a claimed SLO |
| `browsing.estimate.confirm-at-probe` | `true` lets a caller's `confirm_at` name the instant a page quotes with — a deployment that states it has published the clock |
| `checkout.delivery.methods[]` | a method disappears from `deliveryOptions[]`, is charged the wrong amount, or loses its struck list price; an entry missing a name or a kind stops the pod |
| `checkout.payment.method-code` | blank or absent stops the pod; the wrong code sends a method name no payment system knows |
| `checkout.fulfilment.base-url` | every confirm answers `503 FULFILMENT_UNAVAILABLE` |
| `checkout.fulfilment.token-uri` | the token hop fails, so every confirm answers `503` and the log names the token endpoint |
| `checkout.fulfilment.client-id`, `.client-secret` | the realm rejects the client and every confirm answers `503` |
| the four fault switches — payment, CRM, the delivery-policy exclusion and `browsing.provider.fault` | a fault profile left behind by an earlier run refuses requests nobody expects to be refused |
| the issuer URI | no token validates: every request is `401` |
| the offer seed | the catalogue the basket reads is empty, or the pod refuses to start |
| the profile | the wrong profile's defaults load |

: A wrong value, and how a person notices.

<!-- evidence: services/shopping/src/main/resources/application.yml:28-109, services/shopping/k8s/overlays/k3d/faults/README.md:32-40 -->

The safe direction of each failure is deliberate. A **lost** `browsing.provider.base-url` does not fall back to
a plausible host: the packaged default is the local stand-in, so a cluster that states nothing answers a dead
provider loudly rather than a wrong catalogue quietly. A **lost** `browsing.estimate.confirm-at-probe` is
`false`, so the service's own clock answers and no caller can name the instant a page quotes with. A
half-stated `basket.delivery` block falls back per key, so a stated rate cannot silently free a delivery it
never meant to free; a malformed currency or seed stops the process while the bean is created, not on the
first request. The checkout follows the same rule for the delivery catalogue and for the payment fixture: an
entry without a name, a kind or an amount, a blank method code, or a fault value nobody declared is refused
while the bean is created.

<!-- evidence: services/shopping/src/main/resources/application.yml:99-109, services/shopping/src/main/java/shop/shopping/browsing/BrowsingConfiguration.java:81-107, services/shopping/src/main/java/shop/shopping/basket/BasketConfiguration.java:85-134, services/shopping/src/main/java/shop/shopping/checkout/CheckoutConfiguration.java:14-23 -->

### 3.2 What arrives from a Secret

Four values from two Secrets. `shopping-db` carries the JDBC URL, the user and the password; `shopping-fulfilment`
carries the `client-secret` the token hop presents. Nothing else in the service reads a secret, and no value
of either Secret appears in the repository — the overlays generate them and the Deployment references them by
key. The packaged default for the fulfilment secret is the literal `placeholder`, so a deployment that states
nothing fails at the first confirm rather than at start.

<!-- evidence: services/shopping/k8s/base/deployment.yaml:101-119, services/shopping/k8s/overlays/k3d/kustomization.yaml:45-56, services/shopping/src/main/resources/application.yml:83-89 -->

### 3.3 The offer seed is configuration, and it is load-bearing for one slice only

The seed is the ConfigMap key `offer-fixture.yaml`, mounted at `/etc/shopping/offer-fixture.yaml` and bound
to `basket.offer-fixture.offers` through `SPRING_CONFIG_ADDITIONAL_LOCATION`. Two consequences an operator
must not be surprised by:

- **The mount is not `optional`.** A pod that lost the seed would not fail to start; it would answer `404
  OFFER_NOT_FOUND` to every add, which is a much harder symptom to read than a pod that refuses to start.
- **The seed's read counters are one process's.** Each offer carries an ordered queue of stock answers whose
  last entry repeats, so a scaled-out deployment would split the sequence across pods, and a rolling restart
  starts it over. `replicas: 1` is therefore load-bearing, not a default.

<!-- evidence: services/shopping/k8s/base/deployment.yaml:47-54, services/shopping/k8s/base/deployment.yaml:8, services/shopping/docs/offer-fixture.md:19-27 -->

That seed feeds the **basket** and nothing else. The checkout's re-pricing and the three read routes take
their offers from the provider at `browsing.provider.base-url`, so a basket and a checkout can disagree about
an offer's price — the basket's number comes from the seed, the checkout's from the provider. That is the one
inconsistency of this deployment an operator has to know about before reading the two slices' numbers side by
side.

<!-- evidence: services/shopping/src/main/java/shop/shopping/basket/BasketConfiguration.java:74-91, services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:85, services/shopping/src/main/java/shop/shopping/browsing/ProviderOfferClient.java:44-50 -->

### 3.4 The four provider fault profiles

`browsing.provider.fault` is a configuration value on the one Deployment, never code, an image or a second
manifest; the shipped value is `none`, and a value nothing implements fails where it binds, so a typo is a pod
that refuses to start rather than a healthy provider.

| Profile | What the provider does | What an operator sees |
|---|---|---|
| `none` | answers its documents | the ordinary pages and baskets |
| `unreadable` | answers something the slice cannot read | a refused read: the offer page answers its own `503`, a basket row goes `stale`, `422 PRICE_CHANGED` becomes reachable once the checkout re-prices against it |
| `unavailable` | answers nothing at all | a dead provider: `503` on the offer page, a `500` from the basket routes, which have no code of their own for it |
| `priceChanged` | answers a moved amount on the offer read | `422 PRICE_CHANGED` on the confirm, with the difference — the input that refusal is decided on |

: The four profiles, and the observation each one produces.

The two profiles an operator actually needs are already written as patches —
`k8s/overlays/k3d/faults/catalogue-unavailable.yaml` and `catalogue-price-changed.yaml` — and both change one
`env` entry and nothing else. Apply one with a strategic-merge patch, wait for the rollout, and revert by
removing the entry by name: a plain re-apply of the overlay is **not** a revert, because the patch's `env`
entry is in neither `last-applied-configuration` nor the overlay, and stays. No profile of any slice has been
applied yet; the table above is a reading of the adapters, not a recorded observation.

<!-- evidence: services/shopping/k8s/overlays/k3d/faults/README.md:1-8, services/shopping/k8s/overlays/k3d/faults/README.md:25-45, services/shopping/k8s/overlays/k3d/faults/catalogue-unavailable.yaml:33-35, services/shopping/src/main/java/shop/shopping/browsing/ProviderFault.java:5-42 -->

### 3.5 What the service never reads

No broker address, no CRM endpoint and no feature flag: the service consumes no event channel, the CRM is a
fixture, and the `features_configuration` table is read only by the tools layer that every scaffolded service
of this shop carries. A key for any of them would be a key nothing reads. The provider's address is the one
endpoint this increment **added** — the retired fixture needed none, and the three read routes cannot work
without it.

<!-- evidence: services/shopping/k8s/base/configmap.yaml:9-10, services/shopping/src/main/java/shop/shopping/checkout/FixtureCustomerData.java:14-20, services/shopping/src/main/java/shop/shopping/tools/FeatureConfiguration.java:19-30, services/shopping/src/main/resources/application.yml:91-103 -->
