#!/usr/bin/env bash
# Deploy the pgoutbox sidecar of one service: it publishes that service database's `outbox` table to
# Kafka from PostgreSQL's logical decoding stream, so nothing polls the table.
#
#   pgoutbox.sh <fulfillment|shopping|catalog> <build|import|up|down|status> [--purge]
#
#   build   cross-compile for linux/arm64 and build the image (one image, every service)
#   import  hand the image to the cluster node and re-point the tag kubelet pulls
#   up      import → config Secret → publication → topics → Deployment → wait Ready
#   down    delete the Deployment and the Secret; `--purge` also drops the slot and the publication
#   status  deployment, pods, and the replication lag measured on the slot
#
# The sidecar cannot take its database URL from the environment: it reads a config file, and that
# file carries the password, so it is built per service from the service's own *-db-* secret and
# mounted out of a Secret.
#
# Catalog is declared but not deployable — `services/catalog` has no outbox writer on this branch, so
# there is no table to decode and no topic to fill. `up` refuses it and says so; `down`/`status` say so
# and exit 0, because a teardown loop must not fail on a service that was never deployed.
set -euo pipefail

SVC=${1:?usage: pgoutbox.sh <fulfillment|shopping|catalog> <build|import|up|down|status> [--purge]}
ACTION=${2:?usage: pgoutbox.sh <fulfillment|shopping|catalog> <build|import|up|down|status> [--purge]}
PURGE=${3:-}
case "$SVC" in
  fulfillment | shopping | catalog) ;;
  *) echo "pgoutbox: unknown service '$SVC' (fulfillment, shopping, catalog)" >&2; exit 2 ;;
esac
case "$PURGE" in
  '' | --purge) ;;
  *) echo "pgoutbox: unknown option '$PURGE' (only --purge)" >&2; exit 2 ;;
esac

ROOT=$(cd "$(dirname "${BASH_SOURCE[0]}")/../../.." && pwd)
PGOUTBOX=$ROOT/cli/pgoutbox
export KUBECONFIG=${KUBECONFIG:-$ROOT/.agents/runtime/kubeconfig-shop.yaml}

IMAGE=pgoutbox:latest
NODE=${NODE:-shop-k3s}
PG_NS=catalog
DB=$SVC
DEPLOYMENT=pgoutbox
SECRET=pgoutbox
PG_POD_SELECTOR=app=postgresql
KAFKA_POD_SELECTOR=app=kafka
BROKER=localhost:9092
BROKER_BIN=/opt/kafka/bin
PUBLICATION=outbox_pub
SLOT=$(sed -n 's/^  *slot: *//p' "$PGOUTBOX/config/$SVC.yaml")
# The service's own login must not be able to open a replication connection, so the sidecar reads the
# WAL through its own role: LOGIN + REPLICATION and SELECT on `outbox`, nothing else. Role names are
# cluster-wide, so they are per service.
REPLICATION_ROLE=pgoutbox_$SVC

kubectl() { command kubectl --kubeconfig "$KUBECONFIG" "$@"; }

# One hop into the shared PostgreSQL instance. `psql -U postgres` needs no password inside the pod,
# so the service's own credential never leaves the Secret except to become the sidecar's DSN.
sql() {
  local db=$1 statement=$2 pod
  pod=$(kubectl -n "$PG_NS" get pod -l "$PG_POD_SELECTOR" -o jsonpath='{.items[0].metadata.name}')
  [ -n "$pod" ] || { echo "pgoutbox: no postgres pod in $PG_NS" >&2; return 1; }
  kubectl -n "$PG_NS" exec "$pod" -- psql -U postgres -d "$db" -tAc "$statement"
}

kafka() {
  local pod tool=$1
  shift
  pod=$(kubectl -n "$PG_NS" get pod -l "$KAFKA_POD_SELECTOR" -o jsonpath='{.items[0].metadata.name}')
  [ -n "$pod" ] || { echo "pgoutbox: no kafka pod in $PG_NS" >&2; return 1; }
  kubectl -n "$PG_NS" exec "$pod" -- "$BROKER_BIN/$tool" --bootstrap-server "$BROKER" "$@"
}

# The database Secret the service is actually running with: read off its own Deployment
# (`SPRING_DATASOURCE_URL` → `secretKeyRef`), not guessed from the namespace. The manifests build that
# secret with `secretGenerator` and no `disableNameSuffixHash`, so every content change mints a new
# `<service>-db-<hash>` and leaves the old one behind — "the only `*-db-*` in the namespace" holds right
# after a first deploy and stops holding after the first redeploy. `DB_SECRET=` overrides the lookup.
db_secret() {
  local name count out
  if [ -n "${DB_SECRET:-}" ]; then
    kubectl -n "$SVC" get secret "$DB_SECRET" >/dev/null 2>&1 ||
      { echo "pgoutbox: DB_SECRET=$DB_SECRET does not exist in $SVC" >&2; exit 1; }
    printf '%s' "$DB_SECRET"
    return 0
  fi
  name=$(kubectl -n "$SVC" get deployment "$SVC" -o jsonpath='
    {.spec.template.spec.containers[*].env[?(@.name=="SPRING_DATASOURCE_URL")].valueFrom.secretKeyRef.name}' 2>/dev/null || true)
  name=$(printf '%s' "$name" | tr -s ' ' '\n' | grep . | head -1 || true)
  if [ -n "$name" ] && kubectl -n "$SVC" get secret "$name" >/dev/null 2>&1; then
    printf '%s' "$name"
    return 0
  fi
  out=$(kubectl -n "$SVC" get secret -o name) || { echo "pgoutbox: cannot list secrets in $SVC" >&2; exit 1; }
  name=$(printf '%s\n' "$out" | grep -- '-db-' | cut -d/ -f2 || true)
  count=$(printf '%s' "$name" | grep -c . || true)
  [ "$count" != 0 ] || { echo "pgoutbox: no *-db-* secret in $SVC" >&2; exit 1; }
  [ "$count" = 1 ] || {
    echo "pgoutbox: cannot tell which DB secret $SVC runs with: Deployment $SVC names none and the namespace carries $(printf '%s' "$name" | tr '\n' ' ')—pass DB_SECRET=<name>" >&2
    exit 1
  }
  printf '%s' "$name"
}

secret_field() {
  kubectl -n "$SVC" get secret "$1" -o "go-template={{index .data \"$2\" | base64decode}}"
}

image_id() { podman image inspect --format '{{.Id}}' "$IMAGE"; }

build() {
  mkdir -p "$PGOUTBOX/build"
  ( cd "$PGOUTBOX" && CGO_ENABLED=0 GOOS=linux GOARCH=arm64 \
      go build -trimpath -tags netgo -ldflags '-s -w' -o build/pgoutbox ./cmd/pgoutbox )
  podman build --platform linux/arm64 -t "$IMAGE" -f "$PGOUTBOX/Dockerfile" "$PGOUTBOX/build"
}

import() {
  podman save "$IMAGE" | podman exec -i "$NODE" ctr -n k8s.io images import -
  # kubelet pulls docker.io/library/pgoutbox, the import only creates localhost/pgoutbox; without
  # re-pointing the tag the pod never starts.
  podman exec "$NODE" ctr -n k8s.io images rm "docker.io/library/$IMAGE" >/dev/null 2>&1 || true
  podman exec "$NODE" ctr -n k8s.io images tag "localhost/$IMAGE" "docker.io/library/$IMAGE" >/dev/null
  echo "pgoutbox: imported $IMAGE as docker.io/library/$IMAGE"
}

# `jdbc:postgresql://host:port/db?k=v` → `postgres://user:pass@host:port/db?k=v&sslmode=disable`.
# Percent-encoded rather than concatenated: a password is not a URL component.
dsn_from() {
  DSN_USER=$2 DSN_PASSWORD=$3 python3 - "$1" <<'PY'
import os, sys
from urllib.parse import quote

url = sys.argv[1]
if not url.startswith("jdbc:postgresql://"):
    sys.exit(f"pgoutbox: not a jdbc:postgresql:// URL: {url}")
rest = url[len("jdbc:postgresql://"):]
separator = "&" if "?" in rest else "?"
print("postgres://%s:%s@%s%ssslmode=disable" % (
    quote(os.environ["DSN_USER"], safe=""),
    quote(os.environ["DSN_PASSWORD"], safe=""),
    rest, separator))
PY
}

# The config is a Secret, not a ConfigMap: it carries the DSN with a password in it. The role's own
# password is kept beside it under `role-password`, which is what makes a second `up` reuse the
# credential instead of rotating it.
apply_config() {
  local tmp
  tmp=$(mktemp)
  chmod 600 "$tmp"
  PGOUTBOX_DSN=$DSN python3 - "$PGOUTBOX/config/$SVC.yaml" "$tmp" <<'PY'
import os, sys
text = open(sys.argv[1]).read()
if "__DSN__" not in text:
    sys.exit("pgoutbox: the config template carries no __DSN__")
open(sys.argv[2], "w").write(text.replace("__DSN__", os.environ["PGOUTBOX_DSN"]))
PY
  kubectl -n "$SVC" create secret generic "$SECRET" --from-file=config.yaml="$tmp" \
    --from-literal=role-password="$ROLE_PASSWORD" --dry-run=client -o yaml | kubectl apply -f - >/dev/null
  CONFIG_SHA=$(shasum -a 256 "$tmp" | cut -d' ' -f1)
  rm -f "$tmp"
  echo "pgoutbox: Secret $SVC/$SECRET written from config/$SVC.yaml"
}

# Idempotent, least privilege, and no credential is minted twice: the password already in the Secret is
# reused, so an unchanged `up` is a no-op.
ensure_replication_role() {
  ROLE_PASSWORD=$(kubectl -n "$SVC" get secret "$SECRET" \
    -o 'go-template={{index .data "role-password" | base64decode}}' 2>/dev/null || true)
  [ -n "$ROLE_PASSWORD" ] || ROLE_PASSWORD=$(openssl rand -hex 24)
  sql "$DB" "do \$\$ begin
               if exists (select 1 from pg_roles where rolname = '$REPLICATION_ROLE') then
                 alter role $REPLICATION_ROLE with login replication;
               else
                 create role $REPLICATION_ROLE with login replication;
               end if;
             end \$\$" >/dev/null
  sql "$DB" "alter role $REPLICATION_ROLE password '$ROLE_PASSWORD'" >/dev/null
  sql "$DB" "grant select on outbox to $REPLICATION_ROLE" >/dev/null
  echo "pgoutbox: role $REPLICATION_ROLE may replicate and read public.outbox in $DB"
}

# Idempotent, and never destructive: a missing publication is created, an existing one is proved to
# cover `outbox` and left alone. DDL on a service's own database belongs to its migration.
ensure_publication() {
  local exists covers
  exists=$(sql "$DB" "select count(*) from pg_publication where pubname = '$PUBLICATION'")
  if [ "$exists" = 0 ]; then
    sql "$DB" "create publication $PUBLICATION for table outbox" >/dev/null
    echo "pgoutbox: created publication $PUBLICATION for table outbox in $DB"
    return 0
  fi
  covers=$(sql "$DB" "select count(*) from pg_publication_tables
                      where pubname = '$PUBLICATION' and schemaname = 'public' and tablename = 'outbox'")
  [ "$covers" != 0 ] ||
    { echo "pgoutbox: publication $PUBLICATION exists in $DB but does not publish public.outbox — fix the migration" >&2; exit 1; }
  echo "pgoutbox: publication $PUBLICATION publishes public.outbox in $DB"
}

# The topics are declared here, not by the broker's auto-create default: an auto-created topic is
# `cleanup.policy=delete`, which keeps every snapshot instead of the last one per aggregate.
ensure_topics() {
  local list topic policy
  list=$(kafka kafka-topics.sh --list)
  while read -r topic; do
    case "${topic:-#}" in '' | '#'*) continue ;; esac
    if ! printf '%s\n' "$list" | grep -qx "$topic"; then
      kafka kafka-topics.sh --create --topic "$topic" --partitions 1 --replication-factor 1 \
        --config cleanup.policy=compact >/dev/null
      echo "pgoutbox: created topic $topic (cleanup.policy=compact)"
      continue
    fi
    policy=$(kafka kafka-configs.sh --entity-type topics --entity-name "$topic" --describe 2>/dev/null |
      tr ' ' '\n' | sed -n 's/^cleanup\.policy=//p' | head -1)
    [ "$policy" = compact ] ||
      { echo "pgoutbox: topic $topic exists with cleanup.policy='$policy', not compact — refusing to rewrite it" >&2; exit 1; }
    echo "pgoutbox: topic $topic is compact"
  done <"$PGOUTBOX/config/$SVC.topics"
}

apply_deployment() {
  cat <<EOF | kubectl apply -f - >/dev/null
# One slot, one replica: Recreate, because two replicas would both decode the same slot.
#
# No probes: the image is FROM scratch, so there is no shell for an exec probe, and the sidecar
# exposes no port to probe — the probe server was removed on purpose (see PROVENANCE.md). Process
# liveness is the only readiness signal there is: the sidecar exits non-zero on every fatal
# condition (lost stream, broker rejection, WAL decode failure) and kubelet restarts it. A pod that
# is up while the broker is down is *not* taken out of rotation, because there is no broker to be
# rotated away from and the slot must keep draining.
apiVersion: apps/v1
kind: Deployment
metadata:
  name: $DEPLOYMENT
  namespace: $SVC
  labels:
    app: $DEPLOYMENT
spec:
  replicas: 1
  strategy:
    type: Recreate
  selector:
    matchLabels:
      app: $DEPLOYMENT
  template:
    metadata:
      labels:
        app: $DEPLOYMENT
      annotations:
        # An unchanged pod template is not rolled out, so a rebuilt :latest would keep running the
        # old process and an edited Secret would never be read: the image id and the config's
        # checksum force the restart, and both stay identical when nothing changed.
        pgoutbox/image: "$1"
        pgoutbox/config: "$2"
    spec:
      securityContext:
        runAsNonRoot: true
        runAsUser: 65532
        runAsGroup: 65532
        seccompProfile:
          type: RuntimeDefault
      containers:
        - name: pgoutbox
          image: $IMAGE
          imagePullPolicy: IfNotPresent
          args: ["-config", "/etc/pgoutbox/config.yaml"]
          volumeMounts:
            - name: config
              mountPath: /etc/pgoutbox
              readOnly: true
          resources:
            requests:
              cpu: 50m
              memory: 64Mi
            limits:
              cpu: 500m
              memory: 256Mi
          securityContext:
            allowPrivilegeEscalation: false
            readOnlyRootFilesystem: true
            capabilities:
              drop: ["ALL"]
      volumes:
        - name: config
          secret:
            secretName: $SECRET
EOF
}

not_deployable() {
  cat >&2 <<EOF
pgoutbox: $SVC is declared but not deployable — services/catalog has no outbox writer on this
branch (OfferEditor lives on feat/catalog-service), so there is no outbox table to decode and no
offer topic to fill. Its config stays at cli/pgoutbox/config/catalog.yaml for the branch that adds
that aggregate. Nothing was changed.
EOF
}

up() {
  local db_secret_name image_sha
  db_secret_name=$(db_secret)
  # Read before anything is created: a missing image is a `build` that has not run, and it must not
  # leave a Secret and a publication behind while exiting.
  image_sha=$(image_id) ||
    { echo "pgoutbox: no local $IMAGE — run 'pgoutbox.sh $SVC build' first" >&2; exit 1; }
  import
  ensure_replication_role
  DSN=$(dsn_from "$(secret_field "$db_secret_name" jdbc-url)" "$REPLICATION_ROLE" "$ROLE_PASSWORD")
  apply_config
  ensure_publication
  ensure_topics
  apply_deployment "$image_sha" "$CONFIG_SHA"
  kubectl -n "$SVC" rollout status deployment/"$DEPLOYMENT" --timeout=180s
}

down() {
  kubectl -n "$SVC" delete deployment "$DEPLOYMENT" --ignore-not-found
  kubectl -n "$SVC" delete secret "$SECRET" --ignore-not-found
  [ "$PURGE" = --purge ] || {
    echo "pgoutbox: slot $SLOT and publication $PUBLICATION left in place — 'down --purge' drops both"
    return 0
  }
  # A drop blocks while the slot is in use, so the Deployment is gone by now and this proves it.
  sql "$DB" "select pg_drop_replication_slot('$SLOT') from pg_replication_slots where slot_name = '$SLOT'" >/dev/null
  sql "$DB" "drop publication if exists $PUBLICATION" >/dev/null
  echo "pgoutbox: dropped slot $SLOT and publication $PUBLICATION in $DB"
}

status() {
  local slot_state
  kubectl -n "$SVC" get deployment "$DEPLOYMENT" -o wide || echo "pgoutbox: no Deployment $SVC/$DEPLOYMENT"
  kubectl -n "$SVC" get pods -l "app=$DEPLOYMENT" -o wide || true
  # Lag is read from the slot, not from the table: the services delete their row in the same
  # transaction, so the table is empty after every commit and says nothing about the stream.
  # No space in the size: the fields are split on whitespace when they are printed.
  slot_state=$(sql "$DB" "select active,
                                 coalesce(replace(pg_size_pretty(pg_current_wal_lsn() - confirmed_flush_lsn), ' ', ''), '?'),
                                 wal_status
                          from pg_replication_slots where slot_name = '$SLOT'")
  [ -n "$slot_state" ] ||
    { echo "pgoutbox: slot $SLOT — missing (the sidecar creates it on first start)"; return 0; }
  printf 'pgoutbox: slot %s — active=%s lag=%s wal_status=%s\n' "$SLOT" \
    $(printf '%s' "$slot_state" | tr '|' ' ')
}

case "$ACTION" in
  build) build ;;
  import) import ;;
  up)
    [ "$SVC" != catalog ] || { not_deployable; exit 2; }
    up
    ;;
  down)
    if [ "$SVC" = catalog ]; then not_deployable; exit 0; fi
    down
    ;;
  status)
    if [ "$SVC" = catalog ]; then not_deployable; exit 0; fi
    status
    ;;
  *) echo "pgoutbox: unknown action '$ACTION' (build, import, up, down, status)" >&2; exit 2 ;;
esac
