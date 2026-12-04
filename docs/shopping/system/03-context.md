## 3 Context and dependencies

The service sits between a customer's client and everything that owns product, payment and order data. It
owns what it reads for a customer, the basket and the checkout, and nothing else: the catalogue, stock,
identity, the database, the payment provider and fulfilment's order processing are other people's, and the
service reaches them through one provider, four ports, one issuer and one datasource.

![The shopping service and everything it talks to.](generated/shopping/diagrams/context.svg){#fig-context}

<!-- evidence: docs/specs/basket/index.md:60-74, docs/specs/checkout/index.md:3-5 -->

### 3.1 The systems around it

| Counterpart | What crosses | State of the wiring |
|---|---|---|
| Customer's client | thirteen HTTP routes, authorised by a bearer token | implemented |
| Identity provider (Keycloak, realm `shopping`) | the token the service validates; the realm also provisions a second, non-customer identity | implemented, and part of the service's own provisioning |
| Identity provider, realm of the resource server | the `SCOPE_shopping-service` token the order hop presents to fulfilment, minted by client credentials | implemented; the client-secret comes from a Secret |
| PostgreSQL, database `shopping` | one JSONB document per basket, one summary row per basket, one row per checkout and one row per customer's last recipient | implemented; the same instance serves every service of the shop, one database each |
| Catalogue provider | the listing, the query answer, one offer's content and the delivery-time configuration the estimate walks | **simulated** — one container serving the documents the contracts pin; a real catalogue must satisfy them unchanged |
| The basket's own offer read | price, stock and description of the offers the basket holds | **a seeded fixture inside the basket slice** — the one read of this context the provider does not answer |
| Fulfilment | the frozen order, `POST /orders`, answered `201` or `200` | implemented over HTTP, blocking the customer's request |
| Payment provider | the amount to confirm, answered by a confirmation | **a fake behind the port** — no provider is contracted, no charge is made |
| CRM | the customer's address, the contact write and the placed order | **a fixture behind the port**, and no answer of it can refuse a checkout |
| OpenTelemetry collector | traces and logs over OTLP | implemented in the `k3d` overlay only |

<!-- evidence: services/shopping/src/main/resources/application.yml:49-99, services/shopping/src/test/resources/shopping-realm.json:2-3, services/shopping/k8s/overlays/k3d/kustomization.yaml:37-43, services/shopping/k8s/base/deployment.yaml:104-125, services/shopping/src/main/java/shop/shopping/handover/CheckoutHandovers.java:4-13, services/shopping/src/main/java/shop/shopping/checkout/OrderIntake.java:7-13 -->

Two outbound calls are worth naming precisely, because they are the only places this service waits on another.
The three catalogue reads and the checkout's re-pricing call the provider and block on it, each bounded by the
two configured timeouts, and none retries inside the request. And
the checkout **blocks the customer's request** on fulfilment's answer, bounded by a connect and a read
timeout, and it retries nothing inside the request. A retry is the customer's next confirm, which re-sends a
byte-identical order (D38, element 12 §Timeout).

<!-- evidence: services/shopping/src/main/java/shop/shopping/checkout/FulfilmentOrderIntakeClient.java:36-39, services/shopping/src/main/resources/application.yml:80-89 -->

### 3.2 The identities the service is given, and the ones it refuses

The realm `shopping` carries two identities, and the second one exists for a reason a reader will not
guess: a realm-`shopping` token always carries the realm's default scopes, so a scenario that must show
"a valid token without the customer scope is refused" could not be constructed without an identity that
is valid in this realm and is not a customer.

| Identity | Client | Scope | What it can do here |
|---|---|---|---|
| customer | `customer-client` | `customer` | every basket and checkout route |
| service | `shopping-service-client` | `shopping-service` only | reach the management surface; `403` on every basket and checkout route |
| the service itself | `shopping-service-client` as a service account | `shopping-service` | present the order hop's token to fulfilment — the one scope the outbound call needs |

<!-- evidence: services/shopping/src/test/resources/shopping-realm.json:31, services/shopping/src/test/resources/shopping-realm.json:40-41, services/shopping/src/test/resources/shopping-realm.json:51, services/shopping/src/main/java/shop/shopping/checkout/ServiceTokenClient.java:15-23, docs/specs/checkout/log.md:73 -->

The outbound identity is the same client, used differently: `serviceAccountsEnabled` sits beside the
existing password grant, so the adapter mints and caches its own token and no second client, secret or user
was added. A token hop that fails is `FULFILMENT_UNAVAILABLE`, not a refusal of the customer's data, and it
is the reason an operator can tell a wrong credential from a fulfilment outage.

<!-- evidence: docs/specs/checkout/log.md:73, services/shopping/src/main/java/shop/shopping/checkout/ServiceTokenClient.java:25-33, services/shopping/src/main/java/shop/shopping/checkout/FulfilmentOrderIntakeClient.java:160-173 -->

The issuer address is configuration, and its default is deliberately unresolvable so that a deployment
which forgets to state it fails to start rather than validating tokens against a stranger: the packaged
default names a domain reserved by RFC 2606, the base ConfigMap names a `keycloak` Service in this
namespace that only a self-contained deployment would run, and the `k3d` overlay names the one Keycloak
the shop cluster runs.

<!-- evidence: services/shopping/src/main/resources/application.yml:25-26, services/shopping/k8s/base/configmap.yaml:37, services/shopping/k8s/overlays/k3d/kustomization.yaml:36-42 -->

### 3.3 The database

One logical database per service on one instance: the URL, the user and the password arrive from a Secret
the overlays generate, and Liquibase creates the schema at start. The pool is capped at fifteen
connections, which is the only throughput number this deployment states.

<!-- evidence: services/shopping/src/main/resources/application.yml:10-20, services/shopping/k8s/base/deployment.yaml:126-140 -->

### 3.4 There is no broker

The service consumes no event channel. `spring-kafka` is not on the classpath, no broker address is
configured, and no manifest of this service names one — a key that nothing reads is a key a reader would
mistake for a working integration. The observation path that a broker would feed exists and is exercised
in process; only the transport is deferred.

<!-- evidence: services/shopping/build.gradle:24-34, services/shopping/k8s/base/configmap.yaml:9-10, services/shopping/AGENTS.md:6-8 -->
