#!/usr/bin/env bash
# The checkout contract against the local k3s cluster: one command, no hand-typed secret, no hard-coded
# date. It starts nothing — the cluster must already be GREEN (`.agents/skills/run-apps`).
#
#   prove-local.sh [--dry-run] [--help] [prove run arguments]
#
# `--dry-run` does the whole environment half — cluster verdict and port, token mint, the variable-tier
# assertion and the four route probes — then prints the prove command line with the tokens masked,
# without executing it. `--dry-run` and `--help` are stripped wherever they appear; everything else is
# forwarded to `prove run` verbatim, so `--format json`, `--keep-going` and `--step '<heading>'` work
# unchanged. Scenario files resolve against docs/specs/checkout (the directory the contract's own command
# block runs from), then against the caller's directory, and a file argument replaces the default
# prototypes/checkout-api.prove.md.
#
# A dry run is NOT side-effect free: the first probe is step 1's own `GET /baskets`, which auto-creates
# the customer's basket (basket D29). It is the same request prove would send a second later.
#
# This run is repeatable because the prefill is stateful, exactly as the basket's run is repeatable because it
# starts from its own fresh basket. `ordered` writes the ordering customer's last used recipient
# (`last_recipient`, element 05 RULE-1) and the next read answers it, so a warm database would make step 6 —
# this contract's own open checkout, whose golden states `"recipient": null` — show the recipient the previous
# run left behind. The row is therefore cleared before prove starts, keyed by the token's subject, which is the
# customer the run orders as. The golden is not weakened by this and is not touched: a first visit has nothing
# to prefill, and that is the fact step 6 asserts (element 05 RULE-8, element 11 §1).
#
# Why every value travels as `--var`: prove resolves a variable as capture > `--var` > the document's
# `**vars:**` > `env.<name>.vars`, so the defaults in checkout-api.prove.md (base_url :8082 and the two
# `override-with---var-*` placeholders) would win over prove.yaml. The document is the spec and is not
# edited; the environment is supplied from outside it — and `check_tiers` proves on every run that the
# two tiers still rank that way, so a prove release that flipped the order fails here instead of sending
# the contract with a placeholder in the `Authorization` header.
#
# The probes assert this contract's own facts and nothing it invents. Step 1 is `GET /baskets` → 200 and
# step 24 is `GET /checkouts/B-0000` → `404 {"error": "CHECKOUT_NOT_FOUND"}`: that body is what separates
# a deployed checkout route from a stale image, which answers the framework's own 404 instead. Step 23 is
# `GET /checkouts/{basketId}` → 403 with the service token, and the basket route is probed the same way
# (basket contract step 24), so a misconfigured client is named before step 1 or step 23 reports it.
# `B-0000` is the document's own example id, not a fixture this runner invents.
#
# One hazard this file cannot remove: prove 0.1.0 has no file or environment indirection for a variable, so both
# tokens reach the process table in argv: `ps` shows them to every local user for the life of the run.
set -euo pipefail

here=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
workspace=$(cd -- "$here/../../../.." && pwd)
run_apps="$workspace/.agents/skills/run-apps/scripts/run-apps"
run_apps_label=.agents/skills/run-apps/scripts/run-apps
tokens_env="$workspace/.agents/runtime/tokens.env"
kubeconfig="$workspace/.agents/runtime/kubeconfig-shop.yaml"
document=prototypes/checkout-api.prove.md
base_url=http://127.0.0.1:8082
caller_dir=$PWD

die() {
    printf 'prove-local: %s\n' "$1" >&2
    exit 1
}

usage() {
    cat <<'EOF'
usage: prove-local.sh [--dry-run] [--help] [prove run arguments]

  --dry-run   check the cluster and its shopping port, mint the tokens, verify the variable tiers, probe
              both routes with both tokens, print the masked prove command line and stop; prove is not
              invoked. The first probe is step 1's own GET, which auto-creates the customer's basket
              (basket D29) — a dry run is not side-effect free.
  --help      this text

Everything else is forwarded to `prove run`: `--format json`, `--keep-going`, `--step '<heading>'`, and
scenario files, which resolve against docs/specs/checkout first and the caller's directory second (a file
argument replaces the default prototypes/checkout-api.prove.md). The exit code is prove's own: 0 pass,
1 mismatch, 2 config, 3 input, 4 rate limit.

Requires a GREEN `.agents/skills/run-apps` cluster with the 127.0.0.1:8082 bridge to shopping, and a
deployment that carries the checkout routes — the probes name a stale image instead of letting step 1, or
step 24, report it.
EOF
}

# Status, plus the error code a 404 body carries: `GET /checkouts/B-0000` answers 404 twice — as
# CHECKOUT_NOT_FOUND (step 24) and as the framework's not-found when the route is not deployed at all.
probe() {
    PROBE_TOKEN="$2" python3 -c 'import json, os, sys, urllib.error, urllib.request

request = urllib.request.Request(sys.argv[1], headers={"Authorization": "Bearer " + os.environ["PROBE_TOKEN"]})
try:
    with urllib.request.urlopen(request, timeout=30) as response:
        print(response.status)
except urllib.error.HTTPError as refusal:
    try:
        print(refusal.code, json.loads(refusal.read() or b"{}").get("error", "-"))
    except Exception:
        print(refusal.code, "-")
except TimeoutError:
    print("timeout")
except urllib.error.URLError as failure:
    print("timeout" if isinstance(failure.reason, TimeoutError) else "unreachable")
except Exception:
    print("unreachable")' "$base_url$1"
}

# The first probe repeats step 1's request, which is also the sequence's auto-creation trigger (D29).
# 30 s, not less: step 1 is the service's first JWKS fetch, which is exactly what prove.yaml's
# request_timeout documents, so a slower probe would report a cold pod as a broken one.
preflight() {
    local answer
    answer=$(probe /baskets "$customer_token")
    case $answer in
    200) ;;
    401* | 403*)
        die "GET $base_url/baskets → $answer with SHOPPING_CUSTOMER_TOKEN: the freshly minted token was refused — '$run_apps_label auth', and after a realm edit delete the realm before 'deploy'"
        ;;
    404*)
        die "GET $base_url/baskets → $answer: the running image carries no basket route — '$run_apps_label rebuild shopping' rebuilds, imports and rolls the deployment, which is the fix; 'deploy shopping' alone re-applies manifests and leaves the stale pod answering"
        ;;
    timeout)
        die "GET $base_url/baskets → no answer within 30s: a cold pod's first request is also its JWKS fetch and can be slow — retry, and if it persists check '$run_apps_label status' and '$run_apps_label logs shopping'"
        ;;
    *)
        die "GET $base_url/baskets → $answer: step 1 needs 200 there — the service is not answering it"
        ;;
    esac

    answer=$(probe /baskets "$service_token")
    case $answer in
    403*) ;;
    *) die "GET $base_url/baskets → $answer with SHOPPING_SERVICE_TOKEN: the service token must be recognised and refused as a non-customer (403, basket contract step 24) — '$run_apps_label auth --json' shows the scope it mints" ;;
    esac

    answer=$(probe /checkouts/B-0000 "$customer_token")
    case $answer in
    "404 CHECKOUT_NOT_FOUND") ;;
    401* | 403*)
        die "GET $base_url/checkouts/B-0000 → $answer with SHOPPING_CUSTOMER_TOKEN: the token is not a customer token — '$run_apps_label auth' mints it"
        ;;
    404*)
        die "GET $base_url/checkouts/B-0000 → $answer, i.e. a 404 without the CHECKOUT_NOT_FOUND body: the running image carries no checkout route — '$run_apps_label rebuild shopping' rebuilds, imports and rolls the deployment, which is the fix; 'deploy shopping' alone re-applies manifests and leaves the stale pod answering"
        ;;
    timeout)
        die "GET $base_url/checkouts/B-0000 → no answer within 30s — retry, then '$run_apps_label status' and '$run_apps_label logs shopping'"
        ;;
    *)
        die "GET $base_url/checkouts/B-0000 → $answer: step 24 needs 404 CHECKOUT_NOT_FOUND there — the service is not answering it"
        ;;
    esac

    answer=$(probe /checkouts/B-0000 "$service_token")
    case $answer in
    403*) ;;
    401*)
        die "GET $base_url/checkouts/B-0000 → $answer with SHOPPING_SERVICE_TOKEN: realm 'shopping' or client 'shopping-service-client' is misconfigured — step 23 must answer 403, and '$run_apps_label auth' shows the scope it mints"
        ;;
    *)
        die "GET $base_url/checkouts/B-0000 → $answer with SHOPPING_SERVICE_TOKEN: step 23 needs 403 — the service token must be recognised and refused as a non-customer"
        ;;
    esac
}

# The default estimate's two ends, derived the way the service derives them: today+2 and today+4 in Europe/Warsaw (element
# 05 §Configuration, D43). Derived once at start, so a run that crosses midnight in that zone computes the next day inside the
# service and mismatches steps 3 and 4 — rerun; it is not a contract bug.
warsaw_day() {
    python3 -c 'import sys
from datetime import datetime, timedelta
from zoneinfo import ZoneInfo

print((datetime.now(ZoneInfo("Europe/Warsaw")).date() + timedelta(days=int(sys.argv[1]))).isoformat())' "$1" ||
        die "cannot derive today+$1 in Europe/Warsaw — python3 needs zoneinfo and host tzdata"
}

check_tiers() {
    local shadowed overridden
    shadowed=$(prove explain "$document" --config "$here/prove.yaml" --env local --format json) ||
        die "prove explain $document failed — the contract or prove.yaml is broken"
    overridden=$(prove explain "$document" --config "$here/prove.yaml" --env local --format json "${vars[@]}") ||
        die "prove explain $document with the --var failed — a variable name or value is rejected"
    printf '%s\n%s\n' "$shadowed" "$overridden" | python3 -c 'import json, sys

text = sys.stdin.read()
decoder = json.JSONDecoder()
shadowed, index = decoder.raw_decode(text)
overridden, _ = decoder.raw_decode(text[index:].lstrip())

def tiers(document):
    return {entry["name"]: entry["tier"] for entry in document["data"]["files"][0]["vars"]}

from_document, from_flag = tiers(shadowed), tiers(overridden)
names = sorted(name for name, tier in from_document.items() if tier != "capture")
wrong = [f"{name}: document={from_document.get(name)} --var={from_flag.get(name)}"
         for name in names
         if from_document.get(name) != "markdown" or from_flag.get(name) != "var"]
print("\n".join(wrong), file=sys.stderr)
raise SystemExit(1 if wrong else 0)' ||
        die "prove's variable precedence is not what the harness assumes (every variable the document does not capture must be document=markdown, --var=var; the offenders are listed above) — without --var winning, the run sends placeholders and the document's own base_url"
}

dry_run=0
forward=()
for arg in "$@"; do
    case $arg in
    --dry-run) dry_run=1 ;;
    --help | -h)
        usage
        exit 0
        ;;
    *) forward+=("$arg") ;;
    esac
done
set -- ${forward[@]+"${forward[@]}"}

prove_version=$(prove --version 2>/dev/null || true)
[[ $prove_version == prove\ * ]] ||
    die "'prove' on PATH is not the scenario runner (${prove_version:-nothing}); /usr/bin/prove is Perl's TAP harness"

[[ -x $run_apps ]] || die "$run_apps_label is missing — this runner drives the run-apps skill"

status_json=$("$run_apps" status --json 2>/dev/null || true)
verdict=$(printf '%s' "$status_json" | python3 -c '
import json, sys

try:
    report = json.load(sys.stdin)
except ValueError:
    print("unreadable unreadable none")
    raise SystemExit
port = report.get("apps", {}).get("shopping", {}).get("port")
bridge = any(
    entry.get("localPort") == port
    and entry.get("namespace") == "shopping"
    and entry.get("target") == "svc/shopping"
    and entry.get("alive")
    and entry.get("healthy")
    for entry in report.get("hostProcesses", [])
)
print(report.get("state", "unreadable"), "live" if bridge else "absent", port or "none")
')
read -r state bridge port <<<"$verdict"
[[ $state == green ]] ||
    die "the local cluster is not GREEN (state: $state) — '$run_apps_label deploy' brings it up; this runner starts nothing"
# `run-apps` owns the port map; the runner and prove.yaml only mirror it.
# The offer fixture answers from a per-read queue that lives in ONE process (configmap `offer-fixture.yaml`,
# `reads: 9`), so a second replica splits the reads across two queues and a step's availability golden
# fails as though the golden were wrong. Ask the cluster directly — `run-apps status` reports pods, not
# the replica count.
replicas=$(kubectl --kubeconfig "$kubeconfig" -n shopping get deploy shopping \
    -o jsonpath='{.status.readyReplicas}' 2>/dev/null || true)
[[ $replicas == 1 ]] ||
    die "shopping has ${replicas:-0} ready replica(s); the offer fixture's answer queue is calibrated to a single process — 'kubectl -n shopping scale deploy/shopping --replicas=1', then rerun"
[[ $port == 8082 ]] ||
    die "run-apps reports shopping on port $port, this runner and prove.yaml use 8082 — $run_apps_label is the source of truth, so fix the two mirrors, not the skill"
[[ $bridge == live ]] ||
    die "no live 127.0.0.1:8082 bridge to shopping/svc/shopping — '$run_apps_label deploy shopping' restores it; this runner starts nothing"

"$run_apps" auth --reuse >/dev/null ||
    die "'$run_apps_label auth --reuse' failed — its own error is above; '$run_apps_label deploy' re-imports the realms and '$run_apps_label auth --json' shows the tokens it mints"

token() {
    local line
    line=$(grep -m 1 "^export $1=" "$tokens_env") ||
        die "$tokens_env carries no $1 — '$run_apps_label auth' mints it"
    printf '%s' "${line#*=}" | tr -d "'"
}

customer_token=$(token SHOPPING_CUSTOMER_TOKEN)
service_token=$(token SHOPPING_SERVICE_TOKEN)
[[ -n $customer_token && -n $service_token ]] || die "$tokens_env carries an empty shopping token"

# The customer the run orders as: the token's subject is the `customerId` the handover carries and the key
# `last_recipient` is written under (D14, element 05 RULE-1), so the reset below names the same customer prove does.
customer_subject=$(printf '%s' "$customer_token" | python3 -c 'import base64, json, sys
payload = sys.stdin.read().split(".")[1]
print(json.loads(base64.urlsafe_b64decode(payload + "=" * (-len(payload) % 4)))["sub"])') ||
    die "cannot read the subject of SHOPPING_CUSTOMER_TOKEN — the reset needs the customer `last_recipient` is keyed by"
[[ $customer_subject =~ ^[A-Za-z0-9._:-]+$ ]] ||
    die "the token's subject '$customer_subject' is not the id shape last_recipient is keyed by — not deleting anything"

# The prefill is stateful, so the run clears the one row it would inherit (see the header). `deploy/postgresql` is the
# shop-wide instance of the run-apps skill (`catalog` is its namespace, `postgresql` its deployment name) and `shopping` is the
# logical database that skill creates for this service — the same address its own `postgres_databases` reads. The command's own
# error is printed above this line, so the message names every cause it can have instead of guessing the first: an unready or
# missing instance, a renamed deployment or database, and an image predating `last_recipient` all read differently.
reset_last_recipient() {
    kubectl --kubeconfig "$kubeconfig" -n catalog exec deploy/postgresql -- \
        psql -U postgres -d shopping -tAc "delete from last_recipient where customer_id = '$customer_subject'" >/dev/null ||
        die "cannot clear the ordering customer's last_recipient row — the failed command's own error is above. Check, in this order: '$run_apps_label status' reports the postgresql pod Ready (an unready or recreated instance answers nothing); the deployment is still deploy/postgresql in namespace catalog and its database still 'shopping' (a rename in the skill is the fix, not this file); and only then does an image predating that table (element 15 T8) explain 'relation last_recipient does not exist' — '$run_apps_label rebuild shopping' is the fix for that one"
}

# Each --var shadows the identically named entry of the document's `**vars:**` block.
# Each --var shadows the identically named entry of the document's `**vars:**` block. `est_from` and `est_to` are the default
# estimate's two ends (element 05 §Configuration): steps 3 and 4 assert the basket body the run builds on, and its
# `deliveryEstimate` is that range, so the runner derives it from today exactly as the basket's own runner does.
vars=(
    --var "base_url:$base_url"
    --var "est_from:$(warsaw_day 2)"
    --var "est_to:$(warsaw_day 4)"
    --var "customer_token:$customer_token"
    --var "service_token:$service_token"
)

cd "$here/.."

have_file=0
forward=()
for arg in "$@"; do
    case $arg in
    *.md)
        if [[ -f $arg ]]; then
            have_file=1
        elif [[ -f $caller_dir/$arg ]]; then
            arg="$caller_dir/$arg"
            have_file=1
        else
            die "no scenario file '$arg' in $PWD, $caller_dir or as an absolute path"
        fi
        ;;
    esac
    forward+=("$arg")
done
set -- ${forward[@]+"${forward[@]}"}
if [[ $have_file -eq 0 ]]; then
    set -- "$@" "$document"
fi

check_tiers
preflight

if [[ $dry_run -eq 1 ]]; then
    printf 'prove-local: environment ready, prove not invoked:\n'
    cmd=(prove run --config "$here/prove.yaml" --env local "${vars[@]}" "$@")
    for arg in "${cmd[@]}"; do
        arg=${arg//"$customer_token"/REDACTED}
        arg=${arg//"$service_token"/REDACTED}
        printf ' %q' "$arg"
    done
    printf '\n'
    exit 0
fi

reset_last_recipient

exec prove run --config "$here/prove.yaml" --env local "${vars[@]}" "$@"
