## 2 Authentication and identity

Every route needs a bearer token, and the token must carry the customer scope. Nothing else is consulted: the
customer is the token's subject, and no route accepts an identity from a body, a query parameter or a header.

<!-- evidence: services/shopping/src/main/java/shop/shopping/AppConfiguration.java:48-58, services/shopping/src/main/java/shop/shopping/Scopes.java:10 -->

### 2.1 The token

| Aspect | What the service requires |
|---|---|
| Issuer | the realm `shopping` of the deployment's Keycloak instance; the issuer URI is configuration and is validated at start |
| Signature | JWT, validated against the issuer's keys by the framework's resource server support |
| Authority | `SCOPE_customer` — one authority, spelled as Spring Security reads a token's `scope` claim, on all thirteen routes |
| Session | none: the service is stateless and issues no cookie |
| CSRF | disabled, because no cookie is issued |

<!-- evidence: services/shopping/src/main/resources/application.yml:21-26, services/shopping/src/main/java/shop/shopping/AppConfiguration.java:44-51 -->

The three catalogue reads carry the same authority as the basket and the checkout, and it is demanded before
the handler runs: a caller without the scope is refused instead of read for, and the one scope this realm
knows is the whole of it. No route adds a scope, a role or a second matrix.

<!-- evidence: services/shopping/src/main/java/shop/shopping/AppConfiguration.java:61-90 -->

### 2.2 The two ways a request is refused before any route runs

| Situation | Status | Body |
|---|---|---|
| no token, or a token the issuer did not sign | `401` | empty, with `WWW-Authenticate: Bearer` |
| a valid token without the customer scope | `403` | empty |

Both bodies are empty on purpose: a caller who may not ask is told nothing about what it may not ask about,
and the contract asserts the emptiness with a measured byte count rather than with a status alone.

<!-- evidence: services/shopping/src/main/java/shop/shopping/AppConfiguration.java:93-104, docs/specs/basket/prove-of-done.md:66-67 -->

The service identity of the same realm is the case that makes this contract observable: a token minted for
`shopping-service-client` is valid, carries no customer scope, and is therefore refused with `403` rather than
`401` — the token is good and the authority is missing.

<!-- evidence: services/shopping/src/test/resources/shopping-realm.json:70-71, docs/specs/basket/log.md:119 -->

### 2.3 The channel claim, and the one route that does not read it

Delivery is priced by how the customer arrived. The token carries the answer in a claim named `channel`, and
only the value `smart` (compared without case) changes anything: SMART delivery is free, and every other value
— including none — is the standard arrival. A misspelled claim is not an error, so a client cannot fail a read
by adding a claim the issuer does not know. The checkout reads no claim at all: the delivery it prices is the
method the customer chose, not the channel they arrived by.

<!-- evidence: services/shopping/src/main/java/shop/shopping/customer/Caller.java:5-40, services/shopping/src/main/java/shop/shopping/delivery/DeliveryRates.java:48-53, services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:253-266 -->

The offer page is the second exception, and it is worth knowing because it is a small inconsistency a client
can see: the page's delivery cost is free when the **offer's own price badge** says `SMART`, not when the
token's channel claim does. The basket prices the same delivery from the claim. A customer whose token says
`smart` therefore sees `0,00` on the basket and a charged amount on an offer page that carries no SMART badge,
and the reverse.

<!-- evidence: services/shopping/src/main/java/shop/shopping/browsing/OfferView.java:115-122, docs/specs/browsing-delivery/06-quoted-eta.md:24-26 -->

### 2.4 The credential the service presents — you never carry it

The order hop is the one call this service makes on its own behalf, and its token is not yours: the adapter
mints a `SCOPE_shopping-service` token by client credentials against the realm's `shopping-service-client`,
caches it until shortly before it expires, and presents it to fulfilment. A client of this API therefore never
sees, sends or refreshes that token — and a failure to obtain it is answered as `503 FULFILMENT_UNAVAILABLE`,
never as a refusal of the customer's data.

<!-- evidence: services/shopping/src/main/java/shop/shopping/checkout/ServiceTokenClient.java:15-33, services/shopping/src/main/java/shop/shopping/checkout/FulfilmentOrderIntakeClient.java:160-173, docs/specs/checkout/log.md:73 -->

The catalogue provider takes no credential from a client and none from this service: the deployment states its
base URL and the three reads call it as a trusted in-cluster system. That is a property of the simulated
provider, not a promise about a real catalogue, which would need a client of its own.

<!-- evidence: services/shopping/src/main/java/shop/shopping/browsing/ProviderConfigurationClient.java:21-40, services/shopping/src/main/resources/application.yml:91-103 -->
