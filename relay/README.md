# outbox-relay

Publishes one service's transactional outbox rows to Kafka (`go-outbox` + `franz-go`),
key = `msg_key` so records stay ordered per entity; topics are declared from
`config/<service>.yaml` with `cleanup.policy=compact`. One replica per service,
`strategy: Recreate` — no leader election. The table is never created here: a missing
`outbox` fails fast instead of polling.

    scripts/relay.sh <service> build | import | up | down | status
    build: cross-compile + podman build linux/arm64 · import: podman save | ctr images import
    up: import, apply ConfigMap + Deployment, wait Ready · status: deployment, pods, unpublished rows

Traps: the import lands as `localhost/outbox-relay` but kubelet pulls `docker.io/library/outbox-relay`,
so `import` re-tags it (no `-f` shorthand on `images tag`) and `up` stamps the image id on the pod
template, else a rebuilt `:latest` never rolls out. Catalog declares `offer`, no writer yet, not deployable.
