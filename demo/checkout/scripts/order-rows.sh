#!/usr/bin/env bash
# Fulfilment's own store, per order hash: one row per hash is what "never a second order" means (DoD10).
# A side-effect inspection, not a request — the checkout cannot prove its own idempotence from the outside.
set -euo pipefail

here=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
root=$(cd -- "$here/../../.." && pwd)

kubectl --kubeconfig "$root/.agents/runtime/kubeconfig-shop.yaml" -n catalog exec deploy/postgresql -- \
    psql -U postgres -d fulfillment -c 'select count(*) as order_rows, count(distinct order_hash) as distinct_hashes,
        max(rows_per_hash) as rows_of_the_worst_hash from
        (select order_hash, count(*) as rows_per_hash from order_processing group by order_hash) t'
