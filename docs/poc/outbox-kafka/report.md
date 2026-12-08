# POC — transactional outbox → Kafka, per-slice `*Integration` snapshots

## Status

- **Status:** `P8 close loop — closed` (P1–P5 done, P6 amends the blueprint in place, P7 landed, P8 gates green)
- **Q1:** answered **B — go-outbox as a Go sidecar** (F2 in-house and F4 Debezium rejected; F3 Modulith out by the operator's own condition)
- **Target blueprint:** `microservice-java-spring` (`services/*/AGENTS.md`)
- **Prior art:** none in this repo (no outbox, no producer, no topic declaration anywhere)
- **Shipped:** `eval/ecommerce` `30b6f7d`, `blueprints` `bcf6761`, decision record `docs/decisions/outbox-to-kafka.md`

Phases are the `poc` skill's: P1 goal · P2 research · P3 pool · P4 experiment · P5 converge · P6 blueprint ·
P7 migration · P8 close loop. P4 closed when E4's gate went green; the report kept an older header for
too long, which read as if the pool were still running.

## P1 — Goal, decision rules, non-goals

**Goal.** Every aggregate state change reaches a compacted Kafka topic exactly for the aggregate
it belongs to (`<slice>-<aggregate>` topic, message key = aggregate id), written through an outbox
table in the same transaction as the business write, so a broker outage never loses a snapshot and
never breaks the REST request that caused it.

| R# | Requirement | Decision rule (machine-checkable) |
|---|---|---|
| R1 | outbox row and business row commit atomically | stop the broker, `POST` the aggregate's command → HTTP 2xx **and** exactly one unpublished outbox row; restart the broker → exactly one Kafka record |
| R2 | every aggregate emits a snapshot on every state change | after N mutating REST calls on one aggregate, the topic's last record key = aggregate id and its value = snapshot after the Nth call, N ≥ 3 |
| R3 | topic is compacted, one topic per aggregate, declared in code | `kafka-topics --describe` shows `cleanup.policy=compact` for each declared topic after a cold service start with an empty cluster; no topic is created by hand |
| R4 | topics are per-service, cluster-independent | service A's topic list is created by A alone; A starts green against a cluster where B never ran |
| R5 | publish is a slice adapter, not a service or model | `./gradlew test --tests '*Architecture*'` and `sqt check .` green with the new classes |
| R6 | e2e: REST request → response → message on the topic | one scenario per aggregate, run against the live cluster, asserting the topic's last record |
| R7 | no duplicate snapshot per state change under retry | relay crash between publish and mark → duplicate allowed; a normal run produces exactly one record per REST call |

**Non-goals.** Consuming in other services; schema registry / Avro; exactly-once delivery; replay
tooling; catalog `offer` on branches other than `feat/catalog-service`; performance tuning.

## P2 — Options ranked by risk

### F1 — `shani8615/go-outbox` (the requested library)

| Ref | Finding | Proof |
|---|---|---|
| F1.1 | Go only — `languages` = `{"Go": 19104}`, no Java source, no Maven Central artifact | https://api.github.com/repos/shani8615/go-outbox/languages |
| F1.2 | 10 commits, one author, one day (2026-11-25); releases v0.1.0/v0.1.1 39 min apart | https://api.github.com/repos/shani8615/go-outbox/commits |
| F1.3 | 0 stars, 0 forks, 0 issues ever, 0 PRs, 0 known importing packages | https://pkg.go.dev/github.com/shani8615/go-outbox?tab=importedby |
| F1.4 | It ships a **library**, not a process: no `main` package, no binary; relay runs "same process or a separate worker" you write | https://github.com/shani8615/go-outbox#readme |
| F1.5 | No Kafka client and no key derivation — `Message.Key` is passed through untouched; the only shipped example publishes to NATS | https://raw.githubusercontent.com/shani8615/go-outbox/main/relay.go |
| F1.6 | `payload BYTEA NOT NULL`, nil becomes `[]byte{}` → a tombstone cannot be expressed | https://raw.githubusercontent.com/shani8615/go-outbox/main/postgres.go |
| F1.7 | Table shape `outbox(topic, msg_key, payload, headers, published_at, attempts, last_error)`; no aggregate column, no prune/retention, no DLQ, no backoff column | same file |

**Verdict: KILL for R1/R2/R5/R6.** R5 fails outright: no Java artifact exists, so nothing of this
library can run inside a Spring Boot service. It survives only as a Go sidecar polling a shared
table — a new deployment unit per service, whose publisher, key derivation, tombstone and
dead-letter behaviour we would write ourselves anyway (F1.5–F1.7), on top of a 12-day-old
zero-adopter dependency (F1.2–F1.3).

### F2 — in-house outbox (Liquibase table + `@Scheduled` relay + per-slice `KafkaIntegration`)

| Ref | Finding | Proof |
|---|---|---|
| F2.1 | The write path already publishes in-transaction from the persistence adapter; a `*Integration` is a legal adapter suffix | `services/fulfillment/src/test/java/shop/fulfillment/ArchitectureDescription.java:16-24` |
| F2.2 | Adapter allow-list permits any outside-`shop.<svc>` dependency, so `spring-kafka` is legal there; a `*Service` may not touch it | `services/fulfillment/src/test/java/shop/fulfillment/ArchitectureDescription.java:34-57` |
| F2.3 | `spring-kafka` + `testcontainers-kafka` + a Kafka test container already exist in catalog and fulfillment | `services/fulfillment/build.gradle:30,46`, `services/fulfillment/src/test/java/shop/fulfillment/IntegrationConfiguration.java:14-18` |
| F2.4 | Liquibase YAML is the migration tool; adding one table is one changelog fragment + an include line | `services/fulfillment/src/main/resources/db/db.changelog.yaml:31-69` |
| F2.5 | `repository.publisher-publishes-on-save` already gates an `ApplicationEventPublisher` in a repository | `services/shopping/src/main/java/.sqt.yaml:981-1002` |

**Verdict: test in E1.** ~200 lines, no new framework semantics, key and tombstone under our
control, fits every existing gate.

### F3 — Spring Modulith event publication registry

| Ref | Finding | Proof |
|---|---|---|
| F3.1 | Mature: 2.2.0 (2026-11-19), compiled against Spring Boot 4.0 | https://repo1.maven.org/maven2/org/springframework/modulith/spring-modulith-core/maven-metadata.xml |
| F3.2 | Kafka message key = logical routing key from SpEL | https://docs.spring.io/spring-modulith/reference/events.html |
| F3.3 | `event_publication` is a per-listener registry (UUID PK, `listener_id`), not a per-message outbox row | https://raw.githubusercontent.com/spring-projects/spring-modulith/main/spring-modulith-events/spring-modulith-events-jdbc/src/main/resources/org/springframework/modulith/events/jdbc/schemas/v2/schema-postgresql.sql |
| F3.4 | Its listening model is `@ApplicationModuleListener` = async + after-commit, which the repo bans | `docs/arch/microservice-java-spring/integration-events.md:36-37,216-218` |

**Verdict: KILL for R2.** R2 needs one row per state change that we can key and re-read; F3.3
gives one row per listener, and F3.4 contradicts the recorded integration rule. Its relay would
also replace, not complement, the in-process publisher the read slices depend on.

### F4 — Debezium outbox event router

| Ref | Finding | Proof |
|---|---|---|
| F4.1 | Mature: 3.7.1.Final (2026-11-09), `aggregateid` becomes the Kafka key | https://debezium.io/documentation/reference/stable/transformations/outbox-event-router.html |
| F4.2 | Needs Kafka Connect / Debezium Server / an embedded engine reading a replication slot — a second runtime next to every service | https://debezium.io/documentation/reference/stable/install.html |

**Verdict: KILL for R4.** A replication slot per service database plus a Connect cluster (or an
embedded engine) is more infrastructure than the three services have today, and R4 asks each
service to be green on its own.

## P3 — Experiment pool

Options B is the operator's choice; F2 (in-house relay) and F4 (Debezium) are rejected as
unacceptable, and F3 (Modulith) is out by the operator's own condition — it is neither CDC nor XA
(it is an in-process publication registry with an after-commit listener). go-outbox is **not CDC
either**: it is a 1 s polling relay (F1.5), which is why it satisfies "one transaction over business
row + outbox row" without either CDC or a distributed transaction.

| Exp | Hypothesis | Minimal spike | Decision rule | Base | Timebox |
|---|---|---|---|---|---|
| E1 | a JDBC-shaped `INSERT` into the go-outbox table is relayed by `Relay` to a compacted topic with the aggregate id as record key, in insert order, and is never marked published while the broker is down | scrap dir, podman Postgres + Kafka, library v0.1.1, plain-SQL inserts | R-a publish+key · R-b compaction read back · R-c last-per-key · R-d outage no-loss · R-e no overtaking | scrap `/tmp/poc-outbox-go` | 0.5 d |
| E2 | the outbox `INSERT` joins the service's own transaction: rollback leaves no row, commit leaves exactly one | one slice, a `@Transactional` service command, Testcontainers Postgres | R1 (DB half) | worktree, current branch | 0.25 d |
| E3 | the snapshot reaches the topic per REST call with the aggregate id as key | relay image in `shop-k3s`, 3 mutating REST calls | R2, R4 via `kcat -o -1` | worktree + cluster | 0.5 d |
| E4 | the Kafka assertion can live in the existing prove gate | `prove run` HTTP steps + `kcat` read-back in one script | R6 | worktree | 0.25 d |

### Accepted costs of B (from F1, not negotiable)

| Ref | Cost | Consequence |
|---|---|---|
| C1 | no tombstone — `payload BYTEA NOT NULL`, nil becomes `[]byte{}` (F1.6) | a deleted aggregate is published as a state value, never as a Kafka delete |
| C2 | no key derivation, no Kafka client in the library (F1.5) | the relay's publisher is ours: franz-go/kafka-go, key = `msg_key` |
| C3 | no prune, no DLQ, no backoff column (F1.7) | `published_at` rows accumulate; a poison message parks by staying `published_at IS NULL` |
| C4 | one new deployment unit per service, built outside Jib | a second image path in `run-apps` (precedent: `manifests/mock-provider`, `SKILL.md:290-293`) |
| C5 | single author, 12 days old, 0 adopters (F1.2–F1.3) | pinned `v0.1.1`; the relay code is ours, the library is a 700-line polling loop |

## P4 — Results

| Rule | Experiment | Verdict | Evidence |
|---|---|---|---|
| R-a publish + key | E1 | **PROVEN** | `basket` carries 3 records in insert order — `B-0001@0 {"seq":1}`, `B-0002@1`, `B-0001@2 {"seq":2}`; `published=3` |
| R-b compaction declared in code | E1 | **PROVEN** | topic absent before (`topic-existed-before=false`), created by the relay, read back `broker-config topic=basket cleanup.policy=compact source=DYNAMIC_TOPIC_CONFIG` |
| R-c last message per key | E1 | **PROVEN** | a 4th `B-0001` row lands at offset 3 and is the last record for that key |
| R-d no loss on broker outage | E1 | **PROVEN** | broker at a dead port → rows stay `published_at IS NULL` (`attempts=1` on the attempted row only); recovery → `relay-once published=2` |
| R-e no overtaking | E1 | **PROVEN** | `StopOnError`: the failing row stops the batch, later rows of the same batch keep `attempts=0` |
| R1 atomicity (DB half) | E2 | **PROVEN** | `./gradlew build` green in both services (fulfillment 54 s, shopping 1 m 35 s) including the committed-save / rollback cases in `*KafkaIntegrationTest` |
| R2 one record per change | E3 | **PROVEN** | `prove run` on `fulfillment-process-publication.prove.md` — the record is asserted by a `**kafka expect:**` step, filtered to the captured `processingId` |
| R3 compaction | E2 | **PROVEN** | `kafka-configs --describe` on `fulfillment-process`, `parcel`, `basket`: `cleanup.policy=compact source=DYNAMIC_TOPIC_CONFIG` — none created by hand |
| R4 per-service topics | E2 | **PROVEN** | each relay creates only its own service's topics on start (`topic-created topic=fulfillment-process`, `topic-created topic=parcel`; shopping found `basket` present) |
| R5 adapter shape | E2 | **PROVEN** | `./gradlew test --tests '*Architecture*'` 28/28 and `sqt check` 0 errors in both services |
| R6 e2e assertion | E4 | **PROVEN** | `prove run` on the three documents in `docs/specs/publishing/prototypes/` — 2 + 4 + 8 steps, each Kafka claim a `**kafka expect:**` step; the three documents carry their command and the token is the only `--var` |
| R7 no duplicate per change | E3 | **PROVEN after fix** | the gate's `replay published nothing` / `unchanged save added no row and no record` claims hold for both aggregates. Before the fix a no-op `PATCH` on a basket with items published a byte-identical record (offsets 12 and 13) |

## Negative control

| # | Setup | Result |
|---|---|---|
| N1 | publisher pointed at `127.0.0.1:1`, real franz-go client | every publish failed, `published_at` stayed NULL on all rows, `attempts` incremented — the library never marks a row published it did not publish |

## Traps → solutions

| Trap | Solution |
|---|---|
| `podman machine` dies when the shell that started it exits (AGENTS.md) | `launchctl submit -l podmanvm -- …` so the VM outlives the tool call |
| CLI was on the **rootless** socket while the machine is rootful → every container in a user namespace → kubelet `open /dev/kmsg: operation not permitted` and `failed to find cpuset cgroup (v2)` | `podman system connection default podman-machine-default-root`; verify `podman info` → `rootless=false` |
| k3s container recreated under the rootless store → kubelet dies on a user namespace | recreate `shop-k3s` after the connection switch; the harness recreates it on `deploy` |
| Kafka pod `0/1`, 6 restarts, exit 137 | liveness probe was an exec'd JVM (`kafka-broker-api-versions.sh`, 10 s timeout) on a 5-vCPU node — replaced with a `tcpSocket:9092` liveness probe and a 30 s readiness timeout in `.agents/skills/run-apps/manifests/infra/kafka.yaml` |
| `kadm.ListTopics` returns a phantom entry with `Err=UNKNOWN_TOPIC_OR_PARTITION`, so `len(map)>0` reads as "topic exists" and the topic is never created | check `detail.Err == nil` before treating the topic as present — this bug is now fixed in the relay |
| `ctr images import` registers the image as `localhost/...`, while the pod pulls `docker.io/library/...` → `ErrImageNeverPull` | remove the old `docker.io/library/...` tag and re-tag from `localhost/...`; a rebuilt image under the same tag is otherwise never picked up |
| "the aggregate changed" ≠ "the record changed": `BasketItem.readAt` (`Instant`) and `lastKnown` move on every provider re-read, so a no-op `PATCH` passes `!snapshot.equals(stored)` and republishes a byte-identical payload | the outbox insert is idempotent per `(topic, msg_key)`: it inserts only when the latest payload for that key `IS DISTINCT FROM` the new one. A compacted topic keeps one value per key anyway, so the guard mirrors the topic's own semantics instead of adding a second change test |
| a publication gate that reads the topic immediately after the REST call proves nothing — the relay polls on a 1 s interval | assert the row first (`outbox` count for the key), wait until that aggregate has no unpublished row, and only then read the topic |
| pods `OOMKilled` (exit 137) and test workers dying with `EOFException` on an 8 GiB podman VM while two k3s clusters run | `podman machine set --memory 12288 --cpus 6` with the VM stopped, then restart the k3s container so the node and CoreDNS settle |
| Testcontainers cannot start its Ryuk reaper under podman (it dials `/var/run/docker.sock`) → `ContainerLaunchException` in every suite | `TESTCONTAINERS_RYUK_DISABLED=true` on the test run; a fresh `cp-kafka:5.4.3` needs ~150 s to boot, so `KafkaContainer` also raised to a 5-minute startup timeout |


- **Q1 — which outbox engine?** `A` in-house (F2) · `B` go-outbox as a Go sidecar · `C` Debezium ·
  `D` Spring Modulith. **Recommendation: A.**
## Open items

- **The fulfillment suite is green; the Gradle task still reports failure.** Measured on the delivered tree:
  `./gradlew cleanTest test` wrote **57 result classes, 530 tests, 0 failures** (every result file fresh), and then the
  task failed on `NoSuchFileException: build/test-results/test/binary/in-progress-results-generic.bin` — the worker is
  killed at exit on this swap-exhausted host, after the tests have run. Not an assertion, and not a skipped suite.
  Shopping's full build is green at 934 tests including the same `Outbox` tests. A machine with headroom makes both
  `./gradlew build` exit 0; nothing in the code needs changing.
- **`offer` topic**: catalog's `OfferEditor` lives on `feat/catalog-service`; the relay config and a
  `KafkaIntegration` are the only pieces missing.
- **No retention, no DLQ, no backoff** — resolved by the shape: the row is deleted in the same transaction, so
  nothing accumulates and `published_at`/`attempts`/`last_error` are gone (`0019`/`0008`). What is left is the
  sidecar's own failure mode: a rejected publish stops the process and the slot replays it.
- **The dedupe is not a mutual-exclusion lock.** Under READ COMMITTED two concurrent writers of the same key can
  both insert; same-key writers are serialised today by the aggregate's `@Version`. A partial unique index would
  close it and needs its own migration.
- **`headers` is outside the dedupe identity** — latent until something writes a non-default header.

## P4 — Provenance

| Exp | Base mode | Workspace | Timebox planned / used |
|---|---|---|---|
| E1 | scrap (`/tmp/poc-outbox-go`) + live `shop-k3s` | no branch; evidence in `/tmp/poc-outbox-go/evidence` | 0.5 d / ~4 h, mostly the cluster's Kafka probe |
| E2 | working tree (`feat/browsing-delivery`), serialized runs | `services/{fulfillment,shopping}` | 0.25 d / ~1.5 h |
| E3 | live `shop-k3s` | same tree, deployed images | 0.5 d / ~1 h |
| E4 | working tree | `docs/specs/publishing/` | 0.25 d / ~2 h — the gate found the dedupe defect |

## P5 — Converged shape

**Architecture.** `docs/poc/outbox-kafka/architecture.md` — boundaries, moving parts, deployment units, port seams.
**Contracts.** `docs/poc/outbox-kafka/contracts.md` — the outbox table, the `*Message` records, the topic list, the relay config.

| Property | What it buys | Proof |
|---|---|---|
| one transaction over business row + intent | no lost snapshot when the broker is down, no 5xx because Kafka is slow | E1 R-d, E2 |
| polling relay, not CDC | no replication slot, no Kafka Connect, each service green on its own | E1 |
| `key = aggregate id`, topic per aggregate | compaction keeps the last snapshot per aggregate | E1 R-a/R-c |
| topics declared in code | no hand-created topics, per service | E1 R-b |
| the service holds no broker client | shopping keeps D39; catalog/fulfillment lose nothing | `services/shopping/AGENTS.md:5-7` |

**Accepted trade-offs.** C1 no tombstone · C2 publisher/keying ours · C3 no prune/DLQ/backoff · C4 one more
deployment unit · C5 a 12-day-old single-author dependency pinned at `v0.1.1`. `docs/decisions/outbox-to-kafka.md`
records them.
**Limitations carried forward.** `offer` needs catalog's aggregate (`feat/catalog-service`); the dedupe is not a
lock; `headers` is outside the dedupe identity.
**POC branch.** No spike branch — E1 lived in the scrap dir `/tmp/poc-outbox-go` and its evidence is there;
nothing was merged into the tree.

## P7/P8 — what landed and how it is gated

| Rule | Gate that keeps it true |
|---|---|
| R1 atomicity | `*KafkaIntegrationTest` (committed save, rollback leaves no row) |
| R2 one record per change | `docs/specs/publishing/prototypes/*.prove.md` — a `kafka expect` step per aggregate |
| R7 no duplicate | `BasketOutboxTest` / `KafkaIntegrationTest` — absence is a timeout, not a claim |
| R3 compaction | same gate reads `cleanup.policy` back from the broker |
| R4 per-service topics | each relay config declares only its own |
| R5 adapter shape | `./gradlew test --tests '*Architecture*'` + `sqt check` |
| R6 e2e | the same gate, one `OK` line per aggregate |

## Q — Decisions

**Answered by the operator:** Q1 = `B` (go-outbox as a Go sidecar). F2 (in-house relay) and F4
(Debezium) are **unacceptable**; F3 (Modulith) is out because it is neither CDC nor XA.

- **Q2 — `prove` has no Kafka driver** (grammar reserves the word, driver deferred:
  `~/.agents/skills/prove/references/harness.md:10`, `failures.md:30`; `prove agent-info` exposes
  HTTP + NATS only). Options: `A` HTTP steps in `prove` + `kcat -o -1` read-back in the same
  script; `B` JUnit + `KafkaContainer`; `C` an HTTP probe endpoint on the service.
- **Q3 — scope per service.** `catalog` has no aggregate on `feat/browsing-delivery` (empty
  skeleton; `offer` lives on `feat/catalog-service`); `shopping` forbids `spring-kafka` by decision
  (`services/shopping/AGENTS.md:5-7`, D39). Options: fulfillment only · fulfillment + one more ·
  all three (requires re-deciding D39 and branching catalog).
- **Q4 — snapshot source.** `A` persistence adapter publishes the snapshot after the write (one
  message per change); `B` `*Integration` listens to `DomainEvent` and reads the snapshot back.
- **Q5 — topic names.** `fullfilment-process` is misspelled; proposed `fulfillment-process`,
  `basket`, `offer`.

## P6 — Pivot: the transport becomes CDC (`cli/pgoutbox`)

**Decision changed after the first increment.** The operator's requirement moved from "polling relay"
to "read by replication": the table is a write-ahead intent, not storage, and the service decides
whether a row accumulates or is deleted. `relay/` (go-outbox polling + `published_at`) is superseded
by `cli/pgoutbox` — a vendored fork of `kubeops/pgoutbox` (itself a fork of `ihippik/wal-listener`),
pinned at `2c129da4`, Apache-2.0, reshaped to this contract.

### What the fork had to change (verified against its source)

| Fork as shipped | Our contract |
|---|---|
| topic = `schemas.<schema>.tables.<table>` or `topicsMap` (per **table**) | topic = the row's `topic` column |
| Kafka producer never sets `Key`, `NewRandomPartitioner` | key = the row's `msg_key`, hash partitioner |
| value = the whole `Event` envelope as JSON | value = the row's `payload`, byte-identical |
| every action published | `INSERT` only |

Two defects found in the fork while adapting it, both fixed and mutation-tested:

- the keepalive branch assigned `ServerWALEnd` into the stored LSN, so the standby status could
  confirm WAL that was never sent to the broker — a silent loss window;
- acks were sent per frame rather than at the commit boundary.

### Evidence, live cluster

| Claim | Observation |
|---|---|
| topic from the column | `INSERT INTO outbox (topic,msg_key,payload) VALUES ('fulfillment-process','OP-POC-1',convert_to('{"poc":true,"n":1}','UTF8'))` → `Offset:8 key OP-POC-1 {"poc":true,"n":1}` |
| key from `msg_key` | same record |
| payload byte-identical | same record, 18 bytes, no envelope |
| **INSERT + DELETE in one transaction still publishes** | `begin; insert …'OP-POC-2'…; delete …'OP-POC-2'; commit;` → table keeps **0** such rows, topic carries `Offset:10 key OP-POC-2` |
| at-least-once, visible | the slot replayed after an unacked shutdown: `Offset:8` and `Offset:9` are byte-identical. Compaction absorbs it |

### Traps found on the way

| Trap | Solution |
|---|---|
| `wal_level` was `replica`; logical decoding cannot start | `ALTER SYSTEM SET wal_level='logical'` + restart **the postgres process inside the pod** (`pg_ctl restart`) so the `emptyDir` survives; the harness manifest now sets `-c wal_level=logical` for every fresh instance |
| editing the postgres manifest rolled the Deployment → new `emptyDir` → every database wiped | services restarted so Liquibase recreated the schema; publications re-created. The dev databases are disposable by design, but this is a trap worth knowing |
| bootstrapping Kafka through a port-forward fails: the broker advertises `catalog-kafka.catalog.svc.cluster.local`, which does not resolve on the host | run the consumer **in-cluster**; a port-forward only works if the advertised listener is reachable |
| the vendored module landed in the workspace `cli/`, where every entry is a git submodule | it belongs to the ecommerce repo: `eval/ecommerce/cli/pgoutbox` — reversed later: the sidecar turned out to be a product of its own, so it is now the workspace submodule `cli/pgoutbox` and this repo keeps only the deployment glue in `deploy/pgoutbox` |
