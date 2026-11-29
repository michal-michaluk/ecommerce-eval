#!/usr/bin/env bash
# Every prove scenario of this repo, twice in a row, against the live k3s cluster.
#
#   run-prove.sh [catalog|fulfillment|shopping|basket|all] [prove run arguments]
#
# The runner starts nothing: the cluster must already be GREEN (`.agents/skills/run-apps`). It checks
# the verdict, mints the Keycloak tokens, derives the two delivery-estimate dates, then runs each
# scenario of the target **twice** and fails non-zero if either pass fails.
#
# Why `--var` and not the documents: prove resolves a variable as capture > `--var` > the document's
# `**vars:**` > `env.<name>.vars`, so a runner value wins over every default a scenario carries. No
# token and no date is ever written into a file — a scenario's `**vars:**` block holds an inert
# placeholder and its own base_url, and this script overrides base_url as well.
#
# From the host it re-executes itself inside the microsandbox (the cluster, the port-forwards and
# `prove` all live in the guest); from the guest it runs directly.
#
# Two disagreements between a service and its suite are visible in the report, never hidden:
#   - catalog carries no element-12 (`/offers`, `/reviews`) surface on this branch, so
#     docs/specs/catalog/prototypes/catalog-http-api.prove.md is not executable here;
#   - fulfillment has no warehouse adapter wired (`InvenTreeWarehouseIntegration` needs a configured
#     token; the manifest has none), so both fulfillment suites stop at their first
#     `POST …/assignment` with a 500.
# Every other scenario is green twice.
#
# Exit: 0 every run passed; 1 a scenario failed (its log path is printed); 2 environment (cluster not
# GREEN, forward absent, token missing); 3 a document or the CLI.
set -euo pipefail

here=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
repo=$here
run_apps_label=.agents/skills/run-apps/scripts/run-apps
run_apps="$repo/$run_apps_label"
tokens_env="$repo/.agents/runtime/tokens.env"
log_dir="$repo/.agents/runtime/logs/prove"
guest_repo=/home/ai/workspace/bottega-ai-mind/eval/ecommerce

die() {
    printf 'run-prove: %s\n' "$1" >&2
    exit "${2:-2}"
}

usage() {
    cat <<'EOF'
usage: run-prove.sh [catalog|fulfillment|shopping|basket|all] [prove run arguments]

  catalog      catalog-http-api (element 12 contract) + catalog's healthcheck
  fulfillment  the e2e suite + the element-11 prototypes contract + fulfillment's healthcheck
  shopping     shopping's healthcheck
  basket       the basket contract (prototypes/basket-api.prove.md)
  all          every target above; the blueprint's devices scenario is validated, never run — it
               targets a device service this cluster does not carry

Extra arguments are forwarded to every `prove run` (`--timeout 60s`, `--keep-going`); the runner
always asks for `--format json` itself. Each scenario runs twice, back to back, against the same
cluster. A run's report is kept in .agents/runtime/logs/prove/ and its path is printed when it fails:
the failing step and its first deviations are printed too. Exit 0 means every run passed.
EOF
}

# ── the guest has prove and the cluster; the host only has msb ────────────────────────────────────
# The cluster lives in the microsandbox (native k3s, run-apps' own `IS_SANDBOX` predicate is the
# presence of the bring-up helper), so a run started on the host re-executes itself in the guest
# rather than reporting the host's absent cluster as RED. RUN_PROVE_LOCAL=1 stays where it is.
if [[ ! -x /usr/local/bin/k3s-cluster-up && ${RUN_PROVE_LOCAL:-0} != 1 ]] && command -v msb >/dev/null 2>&1; then
    quoted=""
    for arg in "$@"; do
        quoted+=" $(printf '%q' "$arg")"
    done
    exec msb exec -u ai agent-pi -- bash -c "cd $guest_repo && exec ./run-prove.sh$quoted"
fi

if ! prove --version 2>/dev/null | grep -q '^prove [0-9]'; then
    die "'prove' on PATH is not the scenario runner (/usr/bin/prove is Perl's TAP harness) — install it or run from the sandbox" 3
fi

target=all
forward=()
skip_next=0
for arg in "$@"; do
    if [[ $skip_next -eq 1 ]]; then
        skip_next=0
        continue
    fi
    case $arg in
    --help | -h)
        usage
        exit 0
        ;;
    --format)
        skip_next=1
        ;;
    --format=*)
        ;;
    catalog | fulfillment | shopping | basket | all)
        target=$arg
        ;;
    *)
        forward+=("$arg")
        ;;
    esac
done

[[ -x $run_apps ]] || die "$run_apps_label is missing — this runner drives the run-apps skill" 2

status_json=$("$run_apps" status --json 2>/dev/null || true)
[[ -n $status_json ]] || die "run-apps status --json printed nothing — the cluster is not reachable" 2
IFS=$'\x1f' read -r state ports live <<<"$(printf '%s' "$status_json" | python3 -c '
import json, sys

report = json.load(sys.stdin)
ports = {name: app.get("port") for name, app in report.get("apps", {}).items()}
live = {entry.get("namespace"): bool(entry.get("alive") and entry.get("healthy"))
        for entry in report.get("hostProcesses", [])}
print("\x1f".join([report.get("state") or "unreadable", json.dumps(ports), json.dumps(live)]))')" ||
    die "cannot read run-apps status --json" 2
[[ $state == green ]] ||
    die "the local cluster is not GREEN (state: ${state:-unreadable}) — '$run_apps_label --k3s native deploy --skip-build' brings it up; this runner starts nothing" 2

port_of() {
    printf '%s' "$ports" | python3 -c 'import json, sys
ports = json.load(sys.stdin)
print(ports.get(sys.argv[1]) or "")' "$1"
}
forward_live() {
    printf '%s' "$live" | python3 -c 'import json, sys
live = json.load(sys.stdin)
sys.exit(0 if live.get(sys.argv[1]) else 1)' "$1"
}

case $target in
catalog) needed=(catalog) ;;
fulfillment) needed=(fulfillment) ;;
shopping | basket) needed=(shopping) ;;
all) needed=(catalog fulfillment shopping) ;;
esac
for service in "${needed[@]}"; do
    port=$(port_of "$service")
    [[ -n $port ]] || die "run-apps reports no port for $service" 2
    forward_live "$service" ||
        die "no live 127.0.0.1:$port bridge to $service/svc/$service — '$run_apps_label --k3s native deploy --skip-build' restores it" 2
done

"$run_apps" --k3s native auth --reuse >/dev/null ||
    die "'$run_apps_label --k3s native auth --reuse' failed — its own error is above; '$run_apps_label --k3s native deploy' re-imports the realms" 2

token() {
    local line
    line=$(grep -m 1 "^export $1=" "$tokens_env") ||
        die "$tokens_env carries no $1 — '$run_apps_label --k3s native auth' mints it" 2
    printf '%s' "${line#*=}" | tr -d "'"
}

# The fulfilment suites key their handover on the order hash and assert 201 on the first one, so every
# pass needs a hash no earlier pass has seen — including the pass that precedes it in the same
# invocation. The nonce is derived per invocation and suffixed with the pass number, never written
# down: `sha256:…-<nonce>-p2` is a different order for the service, so 201 on the handover, 200 on the
# repeat and 409 over a changed payload hold on every run.
run_nonce="${RUN_NONCE:-$(date -u +%Y%m%dt%H%M%S)-$$}"

# Element 05 / D43: the delivery estimate counts calendar days from the customer's day in
# Europe/Warsaw, so the range is derived, never written.
warsaw_day() {
    python3 -c 'import sys
from datetime import datetime, timedelta
from zoneinfo import ZoneInfo

print((datetime.now(ZoneInfo("Europe/Warsaw")).date() + timedelta(days=int(sys.argv[1]))).isoformat())' "$1" ||
        die "cannot derive today+$1 in Europe/Warsaw — python3 needs zoneinfo and tz data" 2
}

mkdir -p "$log_dir"

scenarios=()
kinds=()
services_of=()
add() {
    scenarios+=("$1")
    kinds+=("$2")
    services_of+=("$3")
}

case $target in
catalog)
    add docs/specs/catalog/prototypes/catalog-http-api.prove.md run catalog
    add services/catalog/e2e/healthcheck.prove.md run catalog
    ;;
fulfillment)
    add services/fulfillment/e2e/fulfillment-api.prove.md run fulfillment
    add docs/specs/fulfillment/prototypes/fulfillment-api.prove.md run fulfillment
    add services/fulfillment/e2e/healthcheck.prove.md run fulfillment
    ;;
shopping)
    add services/shopping/e2e/healthcheck.prove.md run shopping
    ;;
basket)
    add docs/specs/basket/prototypes/basket-api.prove.md run shopping
    ;;
all)
    add docs/specs/catalog/prototypes/catalog-http-api.prove.md run catalog
    add services/catalog/e2e/healthcheck.prove.md run catalog
    add services/fulfillment/e2e/fulfillment-api.prove.md run fulfillment
    add docs/specs/fulfillment/prototypes/fulfillment-api.prove.md run fulfillment
    add services/fulfillment/e2e/healthcheck.prove.md run fulfillment
    add services/shopping/e2e/healthcheck.prove.md run shopping
    add docs/specs/basket/prototypes/basket-api.prove.md run shopping
    add .agents/blueprints/microservice-java-spring/e2e/devices.prove.md validate none
    ;;
esac

vars_for() {
    case $1 in
    catalog)
        # Element 12 D35 forbids a fixed date in the contract: the availability start and the two price
        # bounds are derived per run, thirty and sixty days out, exactly as the basket contract derives
        # its estimate.
        printf '%s\0' \
            --var "base_url:http://127.0.0.1:$(port_of catalog)" \
            --var "author_token:$(token CATALOG_AUTHOR_TOKEN)" \
            --var "reviewer_token:$(token CATALOG_REVIEWER_TOKEN)" \
            --var "photographer_token:$(token CATALOG_PHOTOGRAPHER_TOKEN)" \
            --var "sales_token:$(token CATALOG_SALES_TOKEN)" \
            --var "availability_future:$(warsaw_day 30)" \
            --var "price_from_future:$(warsaw_day 30)T00:00:00Z" \
            --var "price_until_future:$(warsaw_day 60)T00:00:00Z"
        ;;
    fulfillment)
        printf '%s\0' \
            --var "base_url:http://127.0.0.1:$(port_of fulfillment)" \
            --var "shopping_token:$(token FULFILLMENT_SHOPPING_TOKEN)" \
            --var "employee_token:$(token FULFILLMENT_EMPLOYEE_TOKEN)" \
            --var "other_employee_token:$(token FULFILLMENT_OTHER_EMPLOYEE_TOKEN)" \
            --var "resolver_token:$(token FULFILLMENT_RESOLVER_TOKEN)" \
            --var "customer_token:$(token FULFILLMENT_CUSTOMER_TOKEN)" \
            --var "run_nonce:$run_nonce-p$2"
        ;;
    shopping)
        printf '%s\0' \
            --var "base_url:http://127.0.0.1:$(port_of shopping)" \
            --var "customer_token:$(token SHOPPING_CUSTOMER_TOKEN)" \
            --var "service_token:$(token SHOPPING_SERVICE_TOKEN)" \
            --var "est_from:$(warsaw_day 2)" \
            --var "est_to:$(warsaw_day 4)"
        ;;
    esac
}

report_run() {
    python3 - "$1" <<'PY'
import json, sys

text = open(sys.argv[1]).read()
start = text.find("{")
if start < 0:
    print("  no JSON report — see the log")
    raise SystemExit
report = json.loads(text[start:])
data = report.get("data") or {}
summary = data.get("summary") or {}
steps = data.get("steps") or []
failed = next((step for step in steps if step.get("status") == "failed"), None)
if failed is None:
    print(f"  {summary.get('passed', 0)} passed of {summary.get('total', 0)} steps")
    raise SystemExit
failure = failed.get("failure") or {}
print(f"  step {failed.get('index')} ({failed.get('name')}): {failure.get('code')} — {failure.get('message')}")
for deviation in (failure.get("deviations") or [])[:6]:
    print(f"    {deviation.get('path')}: {deviation.get('kind')} "
          f"expected {deviation.get('expected')!r} actual {deviation.get('actual')!r}"
          if deviation.get("kind") != "unexpected_in_actual" else f"    {deviation.get('path')}: unexpected in actual")
print(f"  {summary.get('passed', 0)} passed, {summary.get('skipped', 0)} skipped of {summary.get('total', 0)} steps")
PY
}

printf 'run-prove: target %s, %s scenario(s), two passes each, cluster GREEN, nonce %s\n' \
    "$target" "${#scenarios[@]}" "$run_nonce"
failures=0
index=0
while [[ $index -lt ${#scenarios[@]} ]]; do
    scenario=${scenarios[$index]}
    kind=${kinds[$index]}
    service=${services_of[$index]}
    [[ -f $repo/$scenario ]] || die "no scenario file $scenario" 3
    # the e2e suite and the prototype contract share a basename: the log name carries the path
    name=${scenario%.prove.md}
    name=${name//\//-}

    if [[ $kind == validate ]]; then
        for pass in 1 2; do
            log=$log_dir/$name-validate-$pass.log
            if (cd "$repo" && prove validate "$scenario" >"$log" 2>&1); then
                printf '  %-58s validate %s: clean\n' "$scenario" "$pass"
            else
                printf '  %-58s validate %s: FAILED (%s)\n' "$scenario" "$pass" "$log"
                sed 's/^/      /' "$log" >&2
                failures=$((failures + 1))
            fi
        done
        index=$((index + 1))
        continue
    fi

    for pass in 1 2; do
        log=$log_dir/$name-run-$pass.log
        started=$SECONDS
        vars=()
        while IFS= read -r -d '' item; do vars+=("$item"); done < <(vars_for "$service" "$pass")
        if (cd "$repo" && prove run "$scenario" --config "$repo/prove.yaml" --env "$service" \
            --format json ${vars[@]+"${vars[@]}"} ${forward[@]+"${forward[@]}"} >"$log" 2>&1); then
            printf '  %-58s run %s: pass (%ss)\n' "$scenario" "$pass" "$((SECONDS - started))"
        else
            code=$?
            printf '  %-58s run %s: FAILED exit %s (%ss, %s)\n' \
                "$scenario" "$pass" "$code" "$((SECONDS - started))" "${log#"$repo"/}"
            report_run "$log" | sed 's/^/      /' >&2
            failures=$((failures + 1))
        fi
    done
    index=$((index + 1))
done

if [[ $failures -gt 0 ]]; then
    printf 'run-prove: %s failed run(s) — reports in %s\n' "$failures" "${log_dir#"$repo"/}" >&2
    exit 1
fi
printf 'run-prove: every scenario passed twice\n'
