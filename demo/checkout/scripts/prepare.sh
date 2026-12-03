#!/usr/bin/env bash
# Opens the checkout the demo reads: mints the customer token through the run-apps skill, gives the ordering
# customer a basket with both fixture offers, hands it over to checkout, and writes the three values the
# recorded commands address it by — `$BASE`, `$BASKET`, `$REVISION` — to demo/checkout/run/state.env.
#
# Idempotent: the basket is cleared before it is filled, and the customer's `last_recipient` row is cleared
# first, so the open checkout has nothing to prefill (element 05 RULE-8) and every take starts from the same
# page. Requires a GREEN `.agents/skills/run-apps` cluster; this script starts nothing.
set -euo pipefail

here=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
root=$(cd -- "$here/../../.." && pwd)
run_apps="$root/.agents/skills/run-apps/scripts/run-apps"
kubeconfig="$root/.agents/runtime/kubeconfig-shop.yaml"
tokens="$root/.agents/runtime/tokens.env"
base=${BASE_URL:-http://127.0.0.1:8082}
out="$here/../run"

die() {
    printf 'prepare: %s\n' "$1" >&2
    exit 1
}

read -r state port <<<"$("$run_apps" status --json | python3 -c 'import json, sys
report = json.load(sys.stdin)
print(report.get("state", "unreadable"), report.get("apps", {}).get("shopping", {}).get("port") or "none")')"
[[ $state == green ]] || die "the local cluster is not GREEN (state: $state) — '.agents/skills/run-apps/scripts/run-apps deploy' brings it up; this script starts nothing"
[[ $port == 8082 ]] || die "run-apps reports shopping on port $port, the demo addresses 8082 — run-apps owns the port map"

"$run_apps" auth --reuse >/dev/null || die "'run-apps auth --reuse' failed — its own error is above"
token=$(grep -m 1 '^export SHOPPING_CUSTOMER_TOKEN=' "$tokens" | sed "s/^export SHOPPING_CUSTOMER_TOKEN=//; s/^'//; s/'$//")
[[ -n $token ]] || die "$tokens carries no SHOPPING_CUSTOMER_TOKEN — 'run-apps auth' mints it"

customer=$(printf '%s' "$token" | python3 -c 'import base64, json, sys
payload = sys.stdin.read().split(".")[1]
print(json.loads(base64.urlsafe_b64decode(payload + "=" * (-len(payload) % 4)))["sub"])')

kubectl --kubeconfig "$kubeconfig" -n catalog exec deploy/postgresql -- \
    psql -U postgres -d shopping -tAc "delete from last_recipient where customer_id = '$customer'" >/dev/null ||
    die "cannot clear the ordering customer's last_recipient row — the failed command's own error is above"

api() {
    local method=$1 path=$2 body=${3:-} expected=${4:-200} answer status
    if [[ -n $body ]]; then
        answer=$(curl -s -w '\n%{http_code}' -X "$method" -H "Authorization: Bearer $token" \
            -H 'Content-Type: application/json' -d "$body" "$base$path")
    else
        answer=$(curl -s -w '\n%{http_code}' -X "$method" -H "Authorization: Bearer $token" "$base$path")
    fi
    status=${answer##*$'\n'}
    answer=${answer%$'\n'*}
    [[ $status == "$expected" ]] ||
        die "$method $path answered $status, expected $expected — body: $(printf '%.200s' "$answer")"
    printf '%s' "$answer"
}

basket=$(api GET /baskets | jq -r '[.baskets[] | select(.state == "active")][0].basketId // empty') ||
    die "GET /baskets did not answer a basket list — is shopping deployed?"
[[ -n $basket ]] || die "the customer has no active basket — GET /baskets creates one on first call; nothing to hand over"

api PATCH "/baskets/$basket/items" '{"scope":"all","quantity":null}' >/dev/null
api PATCH "/baskets/$basket/items/OF-1001" '{"quantity":1}' >/dev/null
api PATCH "/baskets/$basket/items/OF-1002" '{"quantity":1}' >/dev/null
revision=$(api PATCH "/baskets/$basket/checkout" | jq -r '.revision // empty') ||
    die "PATCH /baskets/$basket/checkout did not answer a handover"
[[ -n $revision ]] || die "the handover answered no revision — the checkout's confirm has nothing to state"

curl -s -H "Authorization: Bearer $token" "$base/checkouts/$basket" >/dev/null ||
    die "GET /checkouts/$basket did not answer — the checkout route is not deployed"

mkdir -p "$out"
cat >"$out/state.env" <<EOF
BASE=$base
BASKET=$basket
REVISION=$revision
EOF

printf 'basket %s handed over at revision %s, checkout open on %s\n' "$basket" "$revision" "$base"
