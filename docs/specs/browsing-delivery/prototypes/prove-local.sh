#!/usr/bin/env bash
# The browsing contract against the local k3s cluster: one command, no hand-typed secret, no date typed
# by hand. It starts nothing — the cluster must already be GREEN (`.agents/skills/run-apps`).
#
#   prove-local.sh [--dry-run] [--help] [prove run arguments]
#
# GREEN is the skill's shop-wide verdict, not "shopping answers": it counts catalog and fulfillment too,
# so `.agents/skills/run-apps/scripts/run-apps deploy shopping` on a cold machine leaves it RED and this
# runner refuses before it mints a token. Bring the whole environment up with the argument-less
# `deploy` (no argument = all three, catalog first); naming services does not add up — the CLI takes
# one, so `deploy catalog` then `deploy fulfillment` then `deploy shopping`. The provider is the one
# piece the skill has no path for: it builds only Gradle/Jib images and applies only a service's own
# kustomization, so the provider is loaded, applied and forwarded by hand — the five commands
# `check_provider` prints (build, save, import, `kubectl apply -k`, `rollout status`) plus the `8090`
# port-forward, and they run once after `deploy`, because the Deployment lands in the `shopping`
# namespace `deploy` creates. An unchanged tag and manifest make `apply -k` a no-op on a resting pod,
# so a re-seeded document needs the `rollout restart` it prints beside them.
#
# `--dry-run` does the whole environment half — cluster verdict and port, the provider's answer, the
# token mint, the variable-tier assertion and the route probes — then prints one prove command line per
# document with the token masked, without executing it. `--dry-run` and `--help` are stripped wherever
# they appear; everything else is forwarded to `prove run` verbatim, so `--format json`, `--keep-going`
# and `--step '<heading>'` reach it unchanged. Scenario files resolve against
# docs/specs/browsing-delivery (the directory the contracts' own command blocks run from), then against
# the caller's directory, and file arguments replace the four default documents.
#
# Two targets, one document each: catalog-api, search-api and offer-api are the service on 8082;
# `mock-provider.prove.md` is the provider on 8090. prove resolves a variable as capture > `--var` > the
# document's `**vars:**` > `env.<name>.vars`, and every one of the four documents declares its own
# `base_url`, so what prove.yaml says never wins: each document is handed its own target as `--var`, and
# `check_tiers` proves on every run that the two tiers still rank that way, so a prove release that flipped
# the order fails here instead of silently sending the route documents to the provider's 8090 (or to
# nothing). No date is derived either: the one date in the documents is offer-api's own
# `confirm_at=2026-12-02T17:40` probe, and the service computes the day from it (element 12 RULE-4).
#
# One token, not two: the three route documents carry `customer_token` and no service token, and their
# refusals (catalog step 5, offer step 4) send no `Authorization` header at all — so this runner mints the
# customer token only, and a run whose documents are all provider ones mints nothing.
#
# The provider is the operator's to run. `run-apps` builds only Gradle images and opens no host port for
# `mock-provider` (§Known gaps), so this runner never builds or applies it. What it demands depends on
# what the run needs: `mock-provider.prove.md` is the only document that talks to 8090, so only a run that
# includes it requires the host bridge, and a route-only run is satisfied by a Ready provider pod (the
# service reads it in-cluster at `browsing-provider-base-url`). Either way the provider is named with the
# exact commands before any step, never as catalog step 1.
#
# A dry run IS side-effect free as a contract run, unlike the basket's and the checkout's: every browsing
# route is a read, no read creates a basket (D28, element 15 §Reused surface) and none reserves stock, so
# the probes are the same requests prove sends a second later, minus the writes. What it does leave behind
# is the environment half: `run-apps auth --reuse` rewrites `.agents/runtime/tokens.env`, and when the
# tokens on disk have expired (the normal case) it mints through Keycloak — starting or refreshing the
# 18081 host forward, which writes `.agents/runtime/state.json` and appends
# `.agents/runtime/logs/port-forward-keycloak.log`. All of it is gitignored and idempotent.
#
# Output: each document runs as its own `prove run` process, so stdout carries one prove output per
# document, in the order named — with `--format json` that is one JSON text per document, four of them for
# the default set, which `jq -s` reads as a stream. The runner's own `prove-local:` lines go to stderr for
# exactly that reason. A failed document does not stop the others (four processes, no `--keep-going`
# needed); the exit code is the first prove code that was not 0, so the whole run still fails.
#
# No single-replica check: the browsing routes hold no per-read state (the provider answers from one
# seeded document, the service answers from it), so the basket's one-process rule has no counterpart here.
#
# One hazard this file cannot remove: prove has no file or environment indirection for a variable value,
# so the customer token reaches the process table in argv — `ps` shows it to every local user for the life
# of the run. The dry-run printout masks it; the real run cannot.
set -euo pipefail

here=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
workspace=$(cd -- "$here/../../../.." && pwd)
run_apps="$workspace/.agents/skills/run-apps/scripts/run-apps"
run_apps_label=.agents/skills/run-apps/scripts/run-apps
tokens_env="$workspace/.agents/runtime/tokens.env"
kubeconfig="$workspace/.agents/runtime/kubeconfig-shop.yaml"
provider_context="$workspace/docs/specs/browsing-delivery/prototypes/mock"
provider_manifests="$workspace/.agents/skills/run-apps/manifests/mock-provider"
service_url=http://127.0.0.1:8082
provider_url=http://127.0.0.1:8090
documents=(prototypes/catalog-api.prove.md prototypes/search-api.prove.md prototypes/offer-api.prove.md prototypes/mock-provider.prove.md)
caller_dir=$PWD

die() {
    printf 'prove-local: %s\n' "$1" >&2
    exit 1
}

usage() {
    cat <<'EOF'
usage: prove-local.sh [--dry-run] [--help] [prove run arguments]

  --dry-run   check the cluster and its shopping port, the provider's answer, mint the customer token,
              verify the variable tiers, probe the three routes with and without a token, print the masked
              prove command line of every document and stop; prove is not invoked. The browsing routes are
              reads, so nothing is created (D28) — but the environment half is written as it is on a real
              run: `.agents/runtime/tokens.env`, and when the tokens have expired, the 18081 Keycloak host
              forward with its `state.json` entry and `logs/port-forward-keycloak.log`.
  --help      this text

A cold machine needs the whole environment first: `.agents/skills/run-apps/scripts/run-apps deploy` with
no argument (all three services, catalog first — the verdict counts every one of them), then the
provider's own build/load/apply commands and its `8090` port-forward, which this runner prints verbatim
when its pod is missing. `--dry-run` never substitutes for that first bring-up.

Everything else is forwarded to `prove run`: `--format json`, `--keep-going`, `--step '<heading>'`, and
scenario files, which resolve against docs/specs/browsing-delivery first and the caller's directory second
(file arguments replace the four default documents). Each document runs with its own `--var base_url`:
catalog-api, search-api and offer-api on 8082, mock-provider on 8090. Each document is its own prove
process, so stdout carries one prove output per document (`jq -s` reads the JSON of a `--format json` run
as a stream) and the runner's own lines go to stderr. A failed document does not stop the others; the exit
code is the first prove code that was not 0: 1 mismatch, 2 config, 3 input, 4 rate limit.

Requires a GREEN `.agents/skills/run-apps` cluster with the 127.0.0.1:8082 bridge to shopping — and, for
the documents the run includes, either a Ready `mock-provider` pod (route documents) or that pod answering
127.0.0.1:8090 (`mock-provider.prove.md`). `run-apps` neither builds its image nor forwards its port, so a
missing provider stops the run with the commands that bring it up.
EOF
}

probe() {
    PROBE_TOKEN="${2:-}" python3 -c 'import os, sys, urllib.error, urllib.request

headers = {}
if os.environ["PROBE_TOKEN"]:
    headers["Authorization"] = "Bearer " + os.environ["PROBE_TOKEN"]
request = urllib.request.Request(sys.argv[1], headers=headers)
try:
    with urllib.request.urlopen(request, timeout=30) as response:
        print(response.status)
except urllib.error.HTTPError as refusal:
    print(refusal.code)
except TimeoutError:
    print("timeout")
except urllib.error.URLError as failure:
    print("timeout" if isinstance(failure.reason, TimeoutError) else "unreachable")
except Exception:
    print("unreachable")' "$1"
}

# The operator's half of the provider, in absolute paths so the commands work from any directory. The image
# is not a Gradle build, so it is loaded the way `run-apps` loads the others (a tar into the cluster's
# containerd). The platform is the node's, not this machine's — the deployment's own comment reads it from
# `kubectl get nodes -o jsonpath='{.items[0].status.nodeInfo.architecture}'`, and it is arm64 here.
provider_image_commands() {
    cat <<EOF
  podman build --platform linux/arm64 -t docker.io/library/mock-provider:latest $provider_context
  podman save -o /tmp/mock-provider.tar docker.io/library/mock-provider:latest
  podman exec -i shop-k3s ctr -n k8s.io images import - < /tmp/mock-provider.tar
  kubectl --kubeconfig $kubeconfig apply -k $provider_manifests
  kubectl --kubeconfig $kubeconfig -n shopping rollout status deployment/mock-provider --timeout=180s
EOF
}

provider_bridge_command() {
    printf '  kubectl --kubeconfig %s -n shopping port-forward svc/mock-provider 8090:8090\n' "$kubeconfig"
}

# Same image tag and an unchanged manifest leave the pod alone, so the seed a restarted pod re-reads needs
# a restart of its own — `apply` and `rollout status` are both no-ops on an already-Ready deployment.
provider_restart_commands() {
    printf '  kubectl --kubeconfig %s -n shopping rollout restart deployment/mock-provider\n' "$kubeconfig"
    printf '  kubectl --kubeconfig %s -n shopping rollout status deployment/mock-provider --timeout=180s\n' "$kubeconfig"
}

# Which of the provider's halves is missing decides the message: no Ready pod needs the image and the
# manifest, a Ready pod with `mock-provider.prove.md` in the run needs the host bridge, and a pod that
# answers a non-200 needs a fresh seed — the deployment's own readiness probe (`GET /offers/OUT-0001`)
# proves the process, not the document.
check_provider() {
    local bridge_needed=$1 answer ready
    answer=$(probe "$provider_url/offers/17215270927")
    if [[ $answer == 200 ]]; then return 0; fi
    ready=$(kubectl --kubeconfig "$kubeconfig" -n shopping get deploy mock-provider \
        -o jsonpath='{.status.readyReplicas}' 2>/dev/null || true)
    # A route document never touches 8090: the service reads the provider in-cluster, so a Ready pod is
    # all this run needs — demanding the host bridge here would fail a run that cannot use it.
    if [[ $bridge_needed -eq 0 && -n $ready ]]; then return 0; fi

    if [[ -z $ready ]]; then
        if [[ $bridge_needed -eq 1 ]]; then
            die "nothing answers $provider_url/offers/17215270927 ($answer) and namespace shopping carries no ready mock-provider pod — $run_apps_label builds only Gradle images and opens no host port for it (SKILL.md §Known gaps), so bring it up by hand:
$(provider_image_commands)
$(provider_bridge_command)"
        fi
        die "$provider_url/offers/17215270927 → $answer and namespace shopping carries no ready mock-provider pod: the route documents read the provider in-cluster, so every page answers 503 without it — $run_apps_label builds only Gradle images (SKILL.md §Known gaps), so load and apply it by hand:
$(provider_image_commands)"
    fi

    case $answer in
    unreachable | timeout)
        die "deploy/mock-provider is Ready in namespace shopping but nothing answers $provider_url ($answer) and mock-provider.prove.md needs that host bridge — $run_apps_label opens none for it, so open one and rerun:
$(provider_bridge_command)"
        ;;
    *)
        die "$provider_url/offers/17215270927 → $answer: the pod is up, so its seed is not the one the contract states — rebuild and re-import the image and restart the pod, because an unchanged manifest leaves the old one running:
$(provider_image_commands)
$(provider_restart_commands)"
        ;;
    esac
}

# Step 1 of each route document, with the token the run carries. 401/403 names the mint, 404 the stale
# image. The last two probes assert what catalog step 5 and offer step 4 assert: the refusal comes before
# any provider read, on both routes.
preflight() {
    local answer

    answer=$(probe "$service_url/catalog/elektronika?page=1&sort=relevance" "$customer_token")
    case $answer in
    200) ;;
    401 | 403)
        die "GET $service_url/catalog/elektronika → $answer with SHOPPING_CUSTOMER_TOKEN: the freshly minted token was refused — '$run_apps_label auth', and after a realm edit delete the realm before 'deploy'"
        ;;
    404)
        die "GET $service_url/catalog/elektronika → 404: the running image carries no catalog route — '$run_apps_label rebuild shopping' rebuilds, imports and rolls the deployment, which is the fix; 'deploy shopping' alone re-applies manifests and leaves the stale pod answering"
        ;;
    timeout)
        die "GET $service_url/catalog/elektronika → no answer within 30s: a cold pod's first request is also its JWKS fetch and can be slow — retry, and if it persists check '$run_apps_label status' and '$run_apps_label logs shopping'"
        ;;
    *)
        die "GET $service_url/catalog/elektronika → $answer: catalog step 1 needs 200 there — the service is not answering it"
        ;;
    esac

    answer=$(probe "$service_url/search?q=iPhone+charger&page=1&sort=relevance" "$customer_token")
    [[ $answer == 200 ]] ||
        die "GET $service_url/search → $answer: search step 1 needs 200 there — one image serves all three routes, so a 404 is the stale pod '$run_apps_label rebuild shopping' fixes and a 401 or 403 the token '$run_apps_label auth' mints"

    answer=$(probe "$service_url/offers/17215270927" "$customer_token")
    [[ $answer == 200 ]] ||
        die "GET $service_url/offers/17215270927 → $answer: offer step 1 needs 200 there — one image serves all three routes, so a 404 is the stale pod '$run_apps_label rebuild shopping' fixes and a 401 or 403 the token '$run_apps_label auth' mints"

    for route in "catalog/elektronika?page=1" "offers/17215270927"; do
        answer=$(probe "$service_url/$route")
        [[ $answer == 401 ]] ||
            die "GET $service_url/$route → $answer without an Authorization header: catalog step 5 and offer step 4 need 401 there, before any provider read — a 200 means the deployment's security rules are too permissive ('$run_apps_label rebuild shopping'), anything else that the service is not answering"
    done
}

# Each document's own target, as `--var`. A document whose name is not here has no stated target, so the
# run stops instead of guessing the service for a provider document or the reverse.
prepare_vars() {
    local document name
    document=$1
    name=${document##*/}
    name=${name%.prove.md}
    case $name in
    mock-provider)
        vars=(--var "base_url:$provider_url")
        ;;
    catalog-api | search-api | offer-api)
        vars=(--var "base_url:$service_url" --var "customer_token:$customer_token")
        ;;
    *)
        die "no target for '$document' — this runner knows catalog-api, search-api and offer-api ($service_url) and mock-provider ($provider_url)"
        ;;
    esac
}

# Does the run include a document of this kind? Asked before anything is started, so a provider-only run
# does not require the service and a route-only run does not require the 8090 host bridge.
in_run() {
    local document name
    for document in "${documents[@]}"; do
        name=${document##*/}
        name=${name%.prove.md}
        [[ $name == "$1" ]] && return 0
    done
    return 1
}

check_tiers() {
    local document=$1 shadowed overridden
    prepare_vars "$document"
    shadowed=$(prove explain "$document" --config "$here/prove.yaml" --env local --format json) ||
        die "prove explain $document failed — the contract or prototypes/prove.yaml is broken"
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
if wrong:
    print("\n".join(wrong), file=sys.stderr)
raise SystemExit(1 if wrong else 0)' ||
        die "prove's variable precedence is not what the harness assumes (every variable the document does not capture must be document=markdown, --var=var; the offenders are listed above) — without --var winning, each document sends its own base_url (the provider's 8090 for a route document, or the reverse) and the route documents their `override-with---var-customer_token` placeholder"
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

cd "$here/.."

files=()
forward=()
for arg in "$@"; do
    case $arg in
    *.md)
        if [[ -f $arg ]]; then
            files+=("$arg")
        elif [[ -f $caller_dir/$arg ]]; then
            files+=("$caller_dir/$arg")
        else
            die "no scenario file '$arg' in $PWD, $caller_dir or as an absolute path"
        fi
        ;;
    *) forward+=("$arg") ;;
    esac
done
set -- ${forward[@]+"${forward[@]}"}
[[ ${#files[@]} -eq 0 ]] || documents=("${files[@]}")

has_route=0
if in_run catalog-api || in_run search-api || in_run offer-api; then has_route=1; fi
has_provider=0
if in_run mock-provider; then has_provider=1; fi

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
if [[ $has_route -eq 1 ]]; then
    [[ $state == green ]] ||
        die "the local cluster is not GREEN (state: $state) — '$run_apps_label deploy' brings it up; this runner starts nothing"
    # `run-apps` owns the port map; this runner and prove.yaml only mirror it.
    [[ $port == 8082 ]] ||
        die "run-apps reports shopping on port $port, this runner and prove.yaml use 8082 — $run_apps_label is the source of truth, so fix the two mirrors, not the skill"
    [[ $bridge == live ]] ||
        die "no live 127.0.0.1:8082 bridge to shopping/svc/shopping — '$run_apps_label deploy shopping' restores it; this runner starts nothing"
else
    # A provider-only run needs the cluster the pod lives in, not the service on top of it.
    [[ $state != none && $state != unreadable ]] ||
        die "the local cluster is not running (state: $state) — $run_apps_label deploy brings it up; this runner starts nothing"
fi

check_provider "$has_provider"

customer_token=
if [[ $has_route -eq 1 ]]; then
    "$run_apps" auth --reuse >/dev/null ||
        die "'$run_apps_label auth --reuse' failed — its own error is above; '$run_apps_label deploy' re-imports the realms and '$run_apps_label auth --json' shows the tokens it mints"

    token() {
        local line
        line=$(grep -m 1 "^export $1=" "$tokens_env") ||
            die "$tokens_env carries no $1 — '$run_apps_label auth' mints it"
        printf '%s' "${line#*=}" | tr -d "'"
    }

    customer_token=$(token SHOPPING_CUSTOMER_TOKEN)
    [[ -n $customer_token ]] || die "$tokens_env carries an empty SHOPPING_CUSTOMER_TOKEN"
fi

for document in "${documents[@]}"; do
    check_tiers "$document"
done

[[ $has_route -eq 0 ]] || preflight

if [[ $dry_run -eq 1 ]]; then
    printf 'prove-local: environment ready, prove not invoked:\n' >&2
    for document in "${documents[@]}"; do
        prepare_vars "$document"
        cmd=(prove run --config "$here/prove.yaml" --env local "${vars[@]}" "$@" "$document")
        for arg in "${cmd[@]}"; do
            printf ' %q' "${arg//"$customer_token"/REDACTED}"
        done
        printf '\n'
    done
    exit 0
fi

status=0
for document in "${documents[@]}"; do
    prepare_vars "$document"
    printf 'prove-local: %s\n' "$document" >&2
    code=0
    prove run --config "$here/prove.yaml" --env local "${vars[@]}" "$@" "$document" || code=$?
    [[ $code -eq 0 || $status -ne 0 ]] || status=$code
done
exit "$status"
