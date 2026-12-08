# Shopping service — basket, checkout and browsing slices

**Stack:** Spring Boot 4 + Java 25 + PostgreSQL + OAuth2/Keycloak
**Architecture:** Vertical slices — bounded contexts as sub-packages
**No messaging.** The service consumes no event channel in this increment (spec D39): `spring-kafka`,
`spring.kafka.*`, the integration-test broker and the Kubernetes broker address are deliberately
absent. Add them back only together with the transport that reads them.
**Deploy:** `k8s/overlays/k3d` — the shared local k3s cluster, one namespace per service. The
cluster and its kubectl context belong to the workspace, not to this service; the
`.agents/skills/run-apps` skill creates it, gets the image in and overrides the addresses to the
shop-wide Postgres, Kafka and Keycloak.

Generated from the `microservice-java-spring` blueprint.

## Gates

| Gate | Command | What it proves |
| --- | --- | --- |
| contract (basket) | `scripts/prove.sh` (add `--dry-run` to check only the environment) | the 24 steps of `docs/specs/basket/prototypes/basket-api.prove.md` against the GREEN local k3s cluster (`127.0.0.1:8082`); the runner mints both realm-`shopping` tokens through `.agents/skills/run-apps`, asserts on every run that `--var` still outranks the document's `**vars:**`, and probes `GET /baskets` with both tokens (customer → 200, service → 403) so a stale image or a misconfigured client is named instead of surfacing as step 1 or step 24 — no secret is typed by hand and no date is derived: a date golden states its own `confirm_at` probe. `--dry-run` is **not** side-effect free: its customer probe is step 1's own request, which auto-creates the customer's basket (D29) |
| contract (checkout) | `scripts/prove-checkout.sh` (add `--dry-run` to check only the environment) | the 24 steps of `docs/specs/checkout/prototypes/checkout-api.prove.md` against the GREEN local k3s cluster (`127.0.0.1:8082`); the runner mints both realm-`shopping` tokens (`customer`, `service`) through `.agents/skills/run-apps`, asserts on every run that `--var` still outranks the document's `**vars:**`, and probes both routes with both tokens (customer → `200 /baskets` and `404 CHECKOUT_NOT_FOUND /checkouts/B-0000`, service → `403` on each) so a stale image or a misconfigured client is named instead of surfacing as step 1 or step 23 — no secret is typed by hand. `--dry-run` is **not** side-effect free: its customer probe is step 1's own request, which auto-creates the customer's basket (basket D29) |
| contract (browsing) | `scripts/prove-browsing.sh` (add `--dry-run` to check only the environment) | the 13 route steps of `docs/specs/browsing-delivery/prototypes/{catalog,search,offer}-api.prove.md` and the 8 steps of `mock-provider.prove.md` — the route documents against the GREEN local k3s cluster (`127.0.0.1:8082`), the provider document against the simulated provider (`127.0.0.1:8090`). Every document declares its own `base_url` and a document's `**vars:**` outranks `prove.yaml`, so the runner hands each one its target as `--var` and asserts on every run that `--var` still outranks the document; it mints the realm-`shopping` customer token through `.agents/skills/run-apps`, names the provider with the commands that bring it up before any step (`run-apps` builds no image and opens no host port for it — a route-only run needs a Ready pod, a run with `mock-provider.prove.md` the 8090 bridge), and probes each route (token → `200`, no token → `401` on `/catalog` and `/offers`). Each document is its own `prove run` process, so `--format json` prints one JSON text per document and a failed document does not hide the others. `--dry-run` creates no basket and reserves no stock (D28), unlike the two rows above — but it writes the environment half as a real run does: `.agents/runtime/tokens.env`, plus the 18081 Keycloak host forward with its `state.json` entry and `logs/port-forward-keycloak.log` when the tokens on disk have expired |
