#!/usr/bin/env bash
# Build, ship and run the outbox relay of one service.
# Usage: relay.sh <fulfillment|shopping|catalog> <build|import|up|down|status>
set -euo pipefail

SVC=${1:?usage: relay.sh <fulfillment|shopping|catalog> <build|import|up|down|status>}
ACTION=${2:?usage: relay.sh <fulfillment|shopping|catalog> <build|import|up|down|status>}
ROOT=$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)
RELAY=$ROOT/relay
export KUBECONFIG=${KUBECONFIG:-$ROOT/.agents/runtime/kubeconfig-shop.yaml}

IMAGE=outbox-relay:latest
NODE=${NODE:-shop-k3s}
PG_NS=catalog
DB=$SVC

case "$SVC" in
  fulfillment|shopping|catalog) ;;
  *) echo "unknown service: $SVC" >&2; exit 2 ;;
esac

db_secret() {
  local out name count
  out=$(kubectl -n "$SVC" get secret -o name) || { echo "cannot list secrets in namespace $SVC" >&2; exit 1; }
  name=$(printf '%s\n' "$out" | grep -- '-db-' | cut -d/ -f2 || true)
  count=$(printf '%s' "$name" | grep -c . || true)
  [ "$count" != 0 ] || { echo "no *-db-* secret in namespace $SVC" >&2; exit 1; }
  [ "$count" = 1 ] || { echo "ambiguous DB secret in namespace $SVC: $(printf '%s' "$name" | tr '\n' ' ')" >&2; exit 1; }
  printf '%s' "$name"
}

image_id() {
  podman image inspect --format '{{.Id}}' "$IMAGE"
}

build() {
  mkdir -p "$RELAY/build"
  ( cd "$RELAY" && CGO_ENABLED=0 GOOS=linux GOARCH=arm64 \
      go build -trimpath -tags netgo -ldflags '-s -w' -o build/outbox-relay . )
  podman build --platform linux/arm64 -t "$IMAGE" -f "$RELAY/Dockerfile" "$RELAY/build"
}

import() {
  podman save "$IMAGE" | podman exec -i "$NODE" ctr -n k8s.io images import -
  # kubelet pulls docker.io/library/outbox-relay, the import only creates
  # localhost/outbox-relay; without re-pointing the tag the pod never starts.
  podman exec "$NODE" ctr -n k8s.io images rm "docker.io/library/$IMAGE" >/dev/null 2>&1 || true
  podman exec "$NODE" ctr -n k8s.io images tag "localhost/$IMAGE" "docker.io/library/$IMAGE" >/dev/null
  echo "imported $IMAGE as docker.io/library/$IMAGE"
}

up() {
  import
  # An unchanged pod template is not rolled out, so a rebuilt :latest would keep
  # running the old process: the image id in the template forces the restart,
  # and stays identical when the image did not change.
  kubectl -n "$SVC" create configmap outbox-relay \
    --from-file=config.yaml="$RELAY/config/$SVC.yaml" --dry-run=client -o yaml | kubectl apply -f -
  sed -e "s|__DB_SECRET__|$(db_secret)|g" -e "s|__IMAGE_ID__|$(image_id)|g" \
    "$RELAY/manifests/$SVC.yaml" | kubectl apply -f -
  kubectl -n "$SVC" rollout status deployment/outbox-relay --timeout=120s
}

down() {
  kubectl -n "$SVC" delete deployment outbox-relay --ignore-not-found
  kubectl -n "$SVC" delete configmap outbox-relay --ignore-not-found
}

status() {
  kubectl -n "$SVC" get deployment outbox-relay -o wide || true
  kubectl -n "$SVC" get pods -l app=outbox-relay -o wide || true
  kubectl -n "$PG_NS" exec deployment/postgresql -- \
    psql -U "$DB" -d "$DB" -tAc 'select count(*) from outbox where published_at is null' \
    | sed 's/^/unpublished outbox rows: /'
}

case "$ACTION" in
  build) build ;;
  import) import ;;
  up) up ;;
  down) down ;;
  status) status ;;
  *) echo "unknown action: $ACTION" >&2; exit 2 ;;
esac
