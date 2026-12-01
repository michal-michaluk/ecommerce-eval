## 3 Configuration and secrets

Everything the service reads comes from three places: the ConfigMap, two Secrets, and the packaged
`application.yml`. The packaged file states a default for every key that has one, so the ConfigMap is where a
deployment *states* a value rather than where it invents one.

<!-- evidence: services/shopping/k8s/base/configmap.yaml:1-28, services/shopping/src/main/resources/application.yml:28-99 -->

### 3.1 The keys, and what each one changes when it is wrong

Which environment variable reads which ConfigMap key is chapter 2's table, because the Deployment states it
and the extractor reads it. What a table of wiring cannot tell an operator is the symptom, so that is what
this one carries.

| Property | Symptom of a wrong value |
|---|---|
| `basket.currency` | every basket opens in the wrong currency, and every offer in the real one is refused as a mismatch |
| `basket.delivery.rate` | every shipment is priced wrong |
| `basket.delivery.freeWhenSmart` | the SMART channel either pays for delivery or gives it away |
| `basket.estimate.default-days.from`, `.to` | every delivery range is wrong, at one end or both |
| `basket.estimate.zone` | the range is counted in the wrong calendar, so a midnight boundary moves it |
| `basket.estimate.fallback` | an absent estimate stops being the named non-answer |
| `checkout.delivery.methods[]` | a method disappears from `deliveryOptions[]`, is charged the wrong amount, or loses its struck list price; an entry missing a name or a kind stops the pod |
| `checkout.payment.method-code` | blank or absent stops the pod; the wrong code sends a method name no payment system knows |
| `checkout.fulfilment.base-url` | every confirm answers `503 FULFILMENT_UNAVAILABLE` |
| `checkout.fulfilment.token-uri` | the token hop fails, so every confirm answers `503` and the log names the token endpoint |
| `checkout.fulfilment.client-id`, `.client-secret` | the realm rejects the client and every confirm answers `503` |
| the three `checkout.*.fault` switches, and the delivery-policy exclusion | a fault profile left behind by an earlier run refuses requests nobody expects to be refused |
| the issuer URI | no token validates: every request is `401` |
| the offer seed | the catalogue the basket reads is empty, or the pod refuses to start |
| the profile | the wrong profile's defaults load |

: A wrong value, and how a person notices.

<!-- evidence: services/shopping/src/main/resources/application.yml:28-99, services/shopping/k8s/overlays/k3d/faults/README.md:31-39 -->

The safe direction of each failure is deliberate. An absent `basket.estimate.*` block answers `unknown`
rather than defaulting to `2…4`, so a lost key hides the delivery line instead of inventing one; a
half-stated `basket.delivery` block falls back per key, so a stated rate cannot silently free a delivery it
never meant to free; a malformed currency or seed stops the process while the bean is created, not on the
first request. The checkout follows the same rule for the delivery catalogue and for the payment fixture: an
entry without a name, a kind or an amount, a blank method code, or a fault value nobody declared is refused
while the bean is created.

<!-- evidence: services/shopping/src/main/java/shop/shopping/basket/BasketConfiguration.java:85-134, services/shopping/src/main/java/shop/shopping/checkout/CheckoutConfiguration.java:14-23, services/shopping/src/main/java/shop/shopping/checkout/FixturePaymentConfirmations.java:28-32 -->

### 3.2 What arrives from a Secret

Four values from two Secrets. `shopping-db` carries the JDBC URL, the user and the password; `shopping-fulfilment`
carries the `client-secret` the token hop presents. Nothing else in the service reads a secret, and no value
of either Secret appears in the repository — the overlays generate them and the Deployment references them by
key. The packaged default for the fulfilment secret is the literal `placeholder`, so a deployment that states
nothing fails at the first confirm rather than at start.

<!-- evidence: services/shopping/k8s/base/deployment.yaml:121-140, services/shopping/k8s/overlays/k3d/kustomization.yaml:45-56, services/shopping/src/main/resources/application.yml:93-99 -->

### 3.3 The offer seed is configuration, and it is load-bearing

The seed is the ConfigMap key `offer-fixture.yaml`, mounted at `/etc/shopping/offer-fixture.yaml` and bound
to `basket.offer-fixture.offers` through `SPRING_CONFIG_ADDITIONAL_LOCATION`. Two consequences an operator
must not be surprised by:

- **The mount is not `optional`.** A pod that lost the seed would not fail to start; it would answer `404
  OFFER_NOT_FOUND` to every add, which is a much harder symptom to read than a pod that refuses to start.
- **The seed's read counters are one process's.** Each offer carries an ordered queue of stock answers whose
  last entry repeats, so a scaled-out deployment would split the sequence across pods, and a rolling restart
  starts it over. `replicas: 1` is therefore load-bearing, not a default.

<!-- evidence: services/shopping/k8s/base/deployment.yaml:47-57, services/shopping/k8s/base/deployment.yaml:104-105, services/shopping/docs/offer-fixture.md:19-30 -->

The checkout's catalogue fixture is the exception that proves the rule: it is **not** configuration. It ships
two offers in code, the basket contract's own, and a test states its own seed when it needs another.

<!-- evidence: services/shopping/src/main/java/shop/shopping/checkout/FixtureOfferSnapshotRead.java:15-20, docs/specs/checkout/log.md:75 -->

### 3.4 What the service never reads

No broker address, no offer-read endpoint, no CRM endpoint and no feature flag: the service consumes no event
channel, the offer read is an in-process adapter on both sides, the CRM is a fixture, and the
`features_configuration` table is read only by the tools layer that every scaffolded service of this shop
carries. A key for any of them would be a key nothing reads.

<!-- evidence: services/shopping/k8s/base/configmap.yaml:9-10, services/shopping/src/main/java/shop/shopping/checkout/FixtureCustomerData.java:14-20, services/shopping/src/main/java/shop/shopping/tools/FeatureConfiguration.java:19-30 -->
