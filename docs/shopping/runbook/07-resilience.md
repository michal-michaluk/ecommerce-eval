## 7 Resilience findings

What the deployment does not define. Each row is a finding, not advice: the repository is silent, and silence
here is what an operator has to plan around.

| Capability | State in this repository | Consequence |
|---|---|---|
| Alerting | absent — no rule, no threshold, no receiver | nothing wakes a human; see chapter 12, GAP-1 |
| Dashboard | absent — no dashboard definition of any kind | no view of the telemetry exists unless someone builds one |
| Service-level objective | absent | no agreed measure of whether the service is doing its job |
| Replicas / high availability | one replica, `replicas: 1` | a restart is a full outage of this service's routes |
| Pod disruption budget | absent | a node drain takes the pod down without a floor |
| Autoscaler | absent | capacity is the resource limits, nothing more |
| Retries inside the service | absent — the retry library is on the classpath and `@EnableRetry` is declared, but no read and no outbound call is retried | a failed offer read is a failed row, and a failed order hop is a `503` the customer retries |
| Circuit breaker | absent | a provider or fulfilment outage is absorbed as per-request failures, not as a fast refusal |
| Timeouts on the catalogue read | declared: connect `2s`, read `5s`, both configuration | one blocking call per read bounded, and changed without a spec change — not a claimed SLO |
| Cache in front of the catalogue read | absent | the provider is asked on every basket, checkout and catalogue request; a provider outage is a failed page, not a stale one |
| Fault injection | four provider profiles and four fixture switches, all deployment configuration | a failed or moved read is reproducible by patching one `env` entry and rolling the pod; no profile has been applied yet |
| Timeouts on the order hop | declared: connect `2s`, read `10s`, both configuration | one blocking call bounded, and changed without a spec change — not a claimed SLO |
| Backup and restore | absent — no backup manifest, no job, no retention policy | the tables' recovery depends on the database's own operations, which this repository does not describe |
| Vertical scaling statement | absent | the JVM is told to use 75 % of a 1.5Gi limit; nothing states what load it is sized for |

: Capabilities an operator would look for, and their state in the repository.

<!-- evidence: services/shopping/src/main/java/shop/shopping/AppConfiguration.java:26-29, services/shopping/src/main/resources/application.yml:80-89, services/shopping/k8s/base/deployment.yaml:131-137 -->

Four of these deserve expansion because they are easy to misread as working features.

**`@EnableRetry` is declared and nothing is retried.** The annotation is on the application configuration and
the retry library is a dependency, but no method carries a retry annotation, no read is retried, and the
order hop states in its own contract that it retries nothing inside the request. The declaration is the
scaffold's, and a reader who sees it may believe a failed dependency is absorbed; it is not.

<!-- evidence: services/shopping/src/main/java/shop/shopping/AppConfiguration.java:26-29, services/shopping/src/main/java/shop/shopping/checkout/FulfilmentOrderIntakeClient.java:86-113 -->

**A healthy basket read is not a fresh read.** The basket stores when a read moved anything, and a read that
answered exactly what the row already said moves only the read instant. That is a deliberate write of
freshness, and it is why a `409` can reach a `GET` on a basket. Any resilience plan that assumes basket reads
never write is wrong for this service; the checkout's read writes nothing, and the three catalogue reads write
nothing at all, which is the asymmetry between the slices.

<!-- evidence: services/shopping/src/main/java/shop/shopping/basket/BasketEditor.java:103-107, services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:56-59, services/shopping/src/main/java/shop/shopping/browsing/BrowsingService.java:27-29 -->

**The order hop is a synchronous dependency of the customer's request.** There is no queue, no outbox and no
callback, so fulfilment's latency is inside the confirm's latency and its outage is a `503` to the customer.
The compensation is the frozen order: a retry after the dependency is back re-sends the byte-identical body,
and fulfilment answers `200 duplicate` when the first call had landed. This is a recorded design choice
(fulfilment D9), not a gap to be planned around as if it were one.

<!-- evidence: services/shopping/src/main/java/shop/shopping/checkout/OrderIntake.java:6-9, docs/specs/checkout/log.md:58 -->

**The one cross-slice write is not transactional with its caller.** `ordered` archives the basket and
remembers the recipient in the checkout's own transaction; a basket archive that fails is a failure the
customer sees after the order exists, and the archive is idempotent so a repeat writes nothing. An operator
who finds an `ordered` checkout beside an `active` basket is looking at exactly that window.

<!-- evidence: services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:112-120, services/shopping/src/main/java/shop/shopping/basket/BasketArchiveService.java:22-30 -->
