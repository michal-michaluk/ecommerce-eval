## 2 Authentication and identity

Every basket and checkout route needs a bearer token, and the token must carry the customer scope. Nothing
else is consulted: the customer is the token's subject, and no route accepts an identity from a body, a query
parameter or a header.

<!-- evidence: services/shopping/src/main/java/shop/shopping/AppConfiguration.java:53-58, services/shopping/src/main/java/shop/shopping/Scopes.java:10 -->

### 2.1 The token

| Aspect | What the service requires |
|---|---|
| Issuer | the realm `shopping` of the deployment's Keycloak instance; the issuer URI is configuration and is validated at start |
| Signature | JWT, validated against the issuer's keys by the framework's resource server support |
| Authority | `SCOPE_customer` — one authority, spelled as Spring Security reads a token's `scope` claim |
| Session | none: the service is stateless and issues no cookie |
| CSRF | disabled, because no cookie is issued |

<!-- evidence: services/shopping/src/main/resources/application.yml:21-26, services/shopping/src/main/java/shop/shopping/AppConfiguration.java:44-51 -->

### 2.2 The two ways a request is refused before any route runs

| Situation | Status | Body |
|---|---|---|
| no token, or a token the issuer did not sign | `401` | empty, with `WWW-Authenticate: Bearer` |
| a valid token without the customer scope | `403` | empty |

Both bodies are empty on purpose: a caller who may not ask is told nothing about what it may not ask
about, and the contract asserts the emptiness with a measured byte count rather than with a status alone.

<!-- evidence: services/shopping/src/main/java/shop/shopping/AppConfiguration.java:87-98, docs/specs/basket/prove-of-done.md:66-67 -->

The service identity of the same realm is the case that makes this contract observable: a token minted for
`shopping-service-client` is valid, carries no customer scope, and is therefore refused with `403` rather
than `401` — the token is good and the authority is missing.

<!-- evidence: services/shopping/src/test/resources/shopping-realm.json:70-71, docs/specs/basket/log.md:119 -->

### 2.3 The channel claim

Delivery is priced by how the customer arrived. The token carries the answer in a claim named `channel`,
and only the value `smart` (compared without case) changes anything: SMART delivery is free, and every
other value — including none — is the standard arrival. A misspelled claim is not an error, so a client
cannot fail a read by adding a claim the issuer does not know. The checkout reads no claim at all: the
delivery it prices is the method the customer chose, not the channel they arrived by.

<!-- evidence: services/shopping/src/main/java/shop/shopping/customer/Caller.java:22-25, services/shopping/src/main/java/shop/shopping/delivery/DeliveryRates.java:48-53, services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:253-266 -->

### 2.4 The credential the service presents — you never carry it

The order hop is the one call this service makes on its own behalf, and its token is not yours: the adapter
mints a `SCOPE_shopping-service` token by client credentials against the realm's `shopping-service-client`,
caches it until shortly before it expires, and presents it to fulfilment. A client of this API therefore
never sees, sends or refreshes that token — and a failure to obtain it is answered as
`503 FULFILMENT_UNAVAILABLE`, never as a refusal of the customer's data.

<!-- evidence: services/shopping/src/main/java/shop/shopping/checkout/ServiceTokenClient.java:15-33, services/shopping/src/main/java/shop/shopping/checkout/FulfilmentOrderIntakeClient.java:160-173, docs/specs/checkout/log.md:73 -->
