#!/usr/bin/env bash
# Runs the publication contracts. Everything they assert lives in the documents: a Kafka `expect`
# step reads the record, so there is no Kafka client here and no claim outside a `.prove.md`.
#
# What remains is the one thing a document cannot do: mint the tokens. A `{{token}}` in a document
# would be a secret in the repository, and `--var` is the only tier above the document's own
# `**vars:**`.
set -euo pipefail

ROOT=$(cd "$(dirname "${BASH_SOURCE[0]}")/../../../.." && pwd)
cd "$(dirname "${BASH_SOURCE[0]}")"

KUBECONFIG=${KUBECONFIG:-$ROOT/.agents/runtime/kubeconfig-shop.yaml}
export KUBECONFIG

chmod 600 "$ROOT/.agents/runtime/tokens.env" 2>/dev/null || true
"$ROOT/.agents/skills/run-apps/scripts/run-apps" auth >/dev/null
set -a
# shellcheck disable=SC1091
source "$ROOT/.agents/runtime/tokens.env"
set +a

order_hash="sha256:publication-$(date -u +%Y%m%dT%H%M%SZ)-$$"
status=0

run() {
  local doc=$1; shift
  echo "== $doc"
  prove run "$doc" --config prove.yaml --env local "$@" || status=1
}

# fulfillment speaks on 8081, shopping on 8082; `base_url` is the only per-document env value.
run fulfillment-process-publication.prove.md \
  --var base_url:http://127.0.0.1:8081 \
  --var shopping_token:"$FULFILLMENT_SHOPPING_TOKEN" \
  --var order_hash:"$order_hash"

for doc in basket-publication.prove.md basket-archive-publication.prove.md; do
  run "$doc" --var base_url:http://127.0.0.1:8082 --var customer_token:"$SHOPPING_CUSTOMER_TOKEN"
done

exit "$status"
