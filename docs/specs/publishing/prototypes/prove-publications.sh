#!/usr/bin/env bash
# Does each service publish its aggregate's snapshot? One `prove run` per phase of each contract, then the
# outbox and the topic read back from inside the cluster: the row the save appended, the record's key and
# value, and the topic's cleanup.policy. It starts no service and never types a secret — the cluster must
# already be GREEN and the tokens come from `.agents/skills/run-apps/scripts/run-apps`.
#
#   prove-publications.sh [--help]
#
# Why one `prove run` per phase: "an unchanged save publishes nothing" is an absence, and an absence is
# only observable between two calls. Each document names its steps so the gate can select them
# (`--step '<heading>'`), read back, and run the next phase — a capture lives only for the rest of its own
# file, so the second run rebinds the aggregate id from `--var`.
#
# Why the absence is proved on the outbox and not on the topic: the snapshot is written to `outbox` in the
# business transaction and a separate relay publishes it on a 1 s poll (`relay/config/*.yaml:5`), so a
# topic read taken right after the REST call is taken before the relay can possibly have acted — it would
# pass an absence claim that is false. The gate therefore asks the database "did this save append a row
# for this aggregate at all", waits until the relay has published every row of that aggregate, and only
# then reads the topic. The topic is the corroboration; the outbox row is the claim.
#
# Why the read-back is here and not a step: a Kafka step in `prove` 1.0.0 fails with `transport-unavailable`
# — *driver "kafka" is not built in this release* — and kcat is not in the broker image, so the read uses
# the Kafka distribution the pod already carries.
#
# A token travels on `prove`'s argv and is visible in `ps` for the length of a run; prove's JSON report
# carries no request headers, which is why replaying a failed report on stderr leaks nothing.
#
# Exit: 0 every claim held, 1 a claim failed, 2 the environment is not ready (cluster, tokens, prove,
# broker, database).
set -euo pipefail

here=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
workspace=$(cd -- "$here/../../../.." && pwd)
run_apps="$workspace/.agents/skills/run-apps/scripts/run-apps"
run_apps_label=.agents/skills/run-apps/scripts/run-apps
tokens_env="$workspace/.agents/runtime/tokens.env"
kubeconfig="$workspace/.agents/runtime/kubeconfig-shop.yaml"
config="$here/prove.yaml"
fulfillment_doc="$here/fulfillment-process-publication.prove.md"
basket_doc="$here/basket-publication.prove.md"
fulfillment_url=http://127.0.0.1:8081
basket_url=http://127.0.0.1:8082
broker_bin=/opt/kafka/bin
broker=localhost:9092
drain_deadline=${PROVE_PUBLICATIONS_DRAIN:-60}

tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
report=$tmp/prove.json
records=$tmp/records.json
claim_err=$tmp/claim.err
failed=0
failed_here=0

die() {
    printf 'prove-publications: %s\n' "$1" >&2
    exit "${2:-2}"
}

usage() {
    cat <<'EOF'
usage: prove-publications.sh [--help]

Runs both publication contracts against the live cluster and reads each aggregate's outbox and topic:

  fulfillment-process  POST /orders (201), then the same order again (200): one outbox row and one record
                       for the processingId the first call answered with, and the replay adds neither.
  basket               GET /baskets (creates on demand), clear, add a line, then the same PATCH again:
                       the last record is the snapshot after the add, and the repeat adds no row and no
                       record.

Each aggregate prints one verdict line; a failed claim prints its reason above it. Exit: 0 all claims
held, 1 a claim failed, 2 the environment is not ready. Requires `run-apps deploy`: this starts nothing.
EOF
}

case ${1:-} in
--help | -h)
    usage
    exit 0
    ;;
*) ;;
esac

# ── environment ────────────────────────────────────────────────────────────────────────────────
prove_version=$(prove --version 2>/dev/null || true)
[[ $prove_version == prove\ * ]] ||
    die "'prove' on PATH is not the scenario runner (${prove_version:-nothing}); /usr/bin/prove is Perl's TAP harness"

[[ -x $run_apps ]] || die "$run_apps_label is missing — this script drives the run-apps skill"

# `run-apps status` is a verdict: it exits 1 for a red cluster and still prints the report, so the output
# is taken either way and only an unparsable payload counts as "cannot read".
status_json=$("$run_apps" status --json 2>/dev/null || true)
read -r state verdict <<<"$(printf '%s' "$status_json" | python3 -c '
import json, sys

try:
    report = json.load(sys.stdin)
except ValueError:
    print("unreadable the report did not parse")
    raise SystemExit

broken = []
for name, entry in report.get("apps", {}).items():
    health = entry.get("health") or [False, "?"]
    if not (entry.get("ready") and health[0]):
        broken.append("%s ready=%s health=%s" % (name, entry.get("ready"), health[1]))
print("%s %s" % (report.get("state", "unreadable"), "; ".join(broken) or "every app ready"))
')"
[[ $state == green ]] ||
    die "the local cluster is not GREEN (state: $state — $verdict) · '$run_apps_label deploy' brings it up; this script starts nothing"

"$run_apps" auth --reuse >/dev/null 2>&1 ||
    die "'$run_apps_label auth --reuse' failed — '$run_apps_label deploy' re-imports the realms"

token() {
    local line
    line=$(grep -m 1 "^export $1=" "$tokens_env") || die "$tokens_env carries no $1 — '$run_apps_label auth' mints it"
    printf '%s' "${line#*=}" | tr -d "'"
}

shopping_token=$(token FULFILLMENT_SHOPPING_TOKEN)
customer_token=$(token SHOPPING_CUSTOMER_TOKEN)
[[ -n $shopping_token && -n $customer_token ]] || die "$tokens_env carries an empty token"

# A fresh hash per run: a fixed one would make the first `POST /orders` of the next run a replay — `200`
# where the document asserts `201` — and then no new row exists to look for.
order_hash="sha256:publication-$(date -u +%Y%m%dT%H%M%SZ)-$$"

pod_of() {
    kubectl --kubeconfig "$kubeconfig" -n catalog get pod -l "app=$1" \
        -o jsonpath='{.items[0].metadata.name}' 2>/dev/null || true
}

kafka_pod=$(pod_of kafka)
[[ -n $kafka_pod ]] || die "no kafka pod in namespace catalog — '$run_apps_label deploy' installs it"
postgres_pod=$(pod_of postgresql)
[[ -n $postgres_pod ]] || die "no postgres pod in namespace catalog — '$run_apps_label deploy' installs it"

kafka() {
    kubectl --kubeconfig "$kubeconfig" -n catalog exec "$kafka_pod" -- "$broker_bin/$1" \
        --bootstrap-server "$broker" "${@:2}"
}

psql_q() {
    kubectl --kubeconfig "$kubeconfig" -n catalog exec "$postgres_pod" -- \
        psql -U postgres -d "$1" -tAc "$2"
}

# ── prove ─────────────────────────────────────────────────────────────────────────────────────
# `--var` carries every environment value, so the documents' own `**vars:**` stay inert placeholders; the
# selected steps are whatever follows. Prove exits 0 when the steps it *executed* passed, which includes a
# `--step` that matched nothing, so the report has to be asked how many steps actually ran.
prove_run() {
    local steps=0 prev="" arg
    for arg in "$@"; do
        [[ $prev == --step ]] && steps=$((steps + 1))
        prev=$arg
    done
    prove run --config "$config" --env local --format json "$@" >"$report" || {
        printf 'prove-publications: a scenario step failed — prove reported:\n' >&2
        cat "$report" >&2
        exit 1
    }
    python3 - "$report" "$steps" <<'PY' || die "the prove report did not show every selected step passing" 1
import json, sys

report, expected = sys.argv[1], int(sys.argv[2])
data = json.load(open(report)).get("data", {})
summary = data.get("summary", {})
if summary.get("failed"):
    print(f"prove reported {summary['failed']} failed step(s)", file=sys.stderr)
    raise SystemExit(1)
if summary.get("passed") != expected:
    passed = [step.get("name") for step in data.get("steps", []) if step.get("status") == "passed"]
    print(f"{summary.get('passed')} step(s) ran, {expected} were selected — ran: {passed}", file=sys.stderr)
    raise SystemExit(1)
PY
}

capture_of() {
    python3 - "$report" "$1" <<'PY'
import json, sys
report, name = sys.argv[1], sys.argv[2]
steps = json.load(open(report)).get("data", {}).get("steps", [])
for step in steps:
    if name in (step.get("captures") or {}):
        print(step["captures"][name])
        raise SystemExit(0)
print(f"prove captured no '{name}' — the step that binds it did not run", file=sys.stderr)
raise SystemExit(1)
PY
}

# ── outbox: the row a save appends, before any relay latency ─────────────────────────────────
# One line `total|unpublished` for this aggregate, straight from the service's own database. `outbox` is
# the library's table (`relay/config/*.yaml:3`): `msg_key` is the aggregate id, `published_at` is set by
# the relay in the same transaction as the mark.
outbox_rows() {
    local db=$1 topic=$2 key=$3
    case $key in
    '' | *[!A-Za-z0-9._:-]*)
        printf 'refusing to interpolate an aggregate id outside [A-Za-z0-9._:-]: %q\n' "$key" >&2
        return 1
        ;;
    esac
    psql_q "$db" "select count(*), count(*) filter (where published_at is null) from outbox where topic = '$topic' and msg_key = '$key'"
}

outbox_expect() {
    local db=$1 topic=$2 key=$3 expected=$4 rows total
    rows=$(outbox_rows "$db" "$topic" "$key") || return 1
    total=${rows%%|*}
    [[ $total == "$expected" ]] && return 0
    printf '%s/%s: %s outbox row(s) for %s, expected %s\n' "$db" "$topic" "$total" "$key" "$expected" >&2
    return 1
}

outbox_at_least() {
    local db=$1 topic=$2 key=$3 floor=$4 rows total
    rows=$(outbox_rows "$db" "$topic" "$key") || return 1
    total=${rows%%|*}
    [[ $total -ge $floor ]] && return 0
    printf '%s/%s: %s outbox row(s) for %s, expected at least %s\n' "$db" "$topic" "$total" "$key" "$floor" >&2
    return 1
}

# The relay polls on a 1 s interval, so an unpublished row is normal for a moment and a record that is
# merely late is not a broken claim. Nothing is read from the topic until this aggregate has no row left
# unpublished: that is the only moment at which a topic read can speak about this save.
outbox_drained() {
    local db=$1 topic=$2 key=$3 deadline rows unpublished
    deadline=$((SECONDS + drain_deadline))
    while :; do
        rows=$(outbox_rows "$db" "$topic" "$key") || return 1
        unpublished=${rows##*|}
        [[ $unpublished == 0 ]] && return 0
        if [[ $SECONDS -ge $deadline ]]; then
            printf '%s/%s: %s row(s) for %s still unpublished after %ss — the relay is not draining\n' \
                "$db" "$topic" "$unpublished" "$key" "$drain_deadline" >&2
            return 1
        fi
        sleep 2
    done
}

# ── topics ────────────────────────────────────────────────────────────────────────────────────
# Every record of one single-partition topic into $records: [{"offset", "key", "payload"}]. The console
# consumer is the read; the log end offset bounds it, because there is no "read to the end" flag, and it
# is read with a direct partition assignment so no consumer group is created by a gate run.
#
# The broker prints `Offset:<n>\t<key>\t<value>` (percent-formatter, no `print.partition`) — confirmed
# against `kafka:4.1.0` — so a line that carries no such field is a format change and fails here instead of
# being skipped into a shorter history that would shift "the last record" backwards.
read_topic() {
    local topic=$1 leo
    leo=$(kafka kafka-get-offsets.sh --topic "$topic" --time -1 2>"$claim_err" | awk -F: 'NF { print $NF }') ||
        die "cannot read the log end offset of $topic: $(head -2 "$claim_err")"
    leo=${leo:-0}
    if [[ $leo -eq 0 ]]; then
        echo '[]' >"$records"
        return 0
    fi
    if ! kafka kafka-console-consumer.sh --topic "$topic" --partition 0 --offset 0 \
        --max-messages "$leo" --timeout-ms 30000 \
        --property print.key=true --property print.offset=true \
        >"$tmp/consumer.out" 2>"$claim_err"; then
        die "reading $topic stopped before its log end offset ($leo) — $(grep -i 'processed a total' "$claim_err" | tail -1); a compacted topic may have removed records, otherwise the broker or the API is unwell"
    fi
    python3 - "$tmp/consumer.out" "$records" <<'PY' || die "the $topic consumer output is not the expected Offset:<n>\t<key>\t<value> shape"
import json, sys

source, target = sys.argv[1], sys.argv[2]
records = []
with open(source) as handle:
    for line in handle:
        line = line.rstrip("\n")
        if not line:
            continue
        fields = line.split("\t")
        if len(fields) < 3 or not fields[0].startswith("Offset:"):
            print("unexpected consumer line: %r" % line[:160], file=sys.stderr)
            raise SystemExit(1)
        try:
            payload = json.loads(fields[-1])
        except ValueError:
            print("the record value is not JSON: %r" % fields[-1][:160], file=sys.stderr)
            raise SystemExit(1)
        records.append({"offset": int(fields[0].split(":", 1)[1]), "key": fields[-2], "payload": payload})
json.dump(records, open(target, "w"))
PY
}

# ── claims ───────────────────────────────────────────────────────────────────────────────────
# `claim <mode> [args]` reads the snapshot `read_topic` just took and exits non-zero with a quotable
# reason when the claim does not hold. `check` records failures instead of aborting, so one run reports
# every claim of both aggregates.
claim() {
    python3 - "$records" "$topic" "$@" <<'PY'
import json, sys

path, topic = sys.argv[1], sys.argv[2]
mode, args = sys.argv[3], sys.argv[4:]


def fail(reason):
    print(f"{topic}: {reason}", file=sys.stderr)
    raise SystemExit(1)


records = json.load(open(path))
last = records[-1] if records else None


def value_of(payload, field):
    """A record key and its aggregate are compared as text: a value object serialises either as a string
    or as its single field, and both mean the same id."""
    found = payload.get(field)
    if isinstance(found, dict) and len(found) == 1:
        found = next(iter(found.values()))
    return found


if mode == "key-count":
    key, expected = args
    count = sum(1 for record in records if record["key"] == key)
    if count != int(expected):
        fail(f"{count} record(s) keyed {key}, expected {expected} (offsets: "
             f"{[r['offset'] for r in records if r['key'] == key]})")

elif mode == "last-key":
    if last is None:
        fail("the topic is empty")
    if last["key"] != args[0]:
        fail(f"the last record is keyed {last['key']!r}, the aggregate is {args[0]!r}")

elif mode == "order-snapshot":
    key, order_hash = args
    if last is None:
        fail("the topic is empty")
    payload = last["payload"]
    if not isinstance(payload, dict):
        fail("the last value is not a JSON snapshot: %r" % (payload,))
    problems = []
    if value_of(payload, "processingId") != key:
        problems.append(f"processingId is {payload.get('processingId')!r}, the key is {key!r}")
    if value_of(payload, "state") != "PENDING":
        problems.append(f"state is {payload.get('state')!r}, a new order is 'PENDING' in the message vocabulary")
    if payload.get("orderHash") != order_hash:
        problems.append(f"orderHash is {payload.get('orderHash')!r}, the request carried {order_hash!r}")
    if problems:
        fail("the last value is not the order-intake snapshot: " + "; ".join(problems))

elif mode == "basket-snapshot":
    key = args[0]
    if last is None:
        fail("the topic is empty")
    payload = last["payload"]
    if not isinstance(payload, dict):
        fail("the last value is not a JSON snapshot: %r" % (payload,))
    problems = []
    if value_of(payload, "basketId") != key:
        problems.append(f"basketId is {payload.get('basketId')!r}, the key is {key!r}")
    if value_of(payload, "state") != "active":
        problems.append(f"state is {payload.get('state')!r}, the basket is 'active'")
    if value_of(payload, "currency") != "PLN":
        problems.append(f"currency is {payload.get('currency')!r}, the basket is 'PLN'")
    if payload.get("lines") != [{"offerId": "OF-1001", "quantity": 1, "selected": True}]:
        problems.append(f"lines is {payload.get('lines')!r}, the last save added OF-1001 ×1")
    revision = value_of(payload, "revision")
    if not isinstance(revision, int) or revision < 1:
        problems.append(f"revision is {revision!r}, a basket saved twice is at least 1")
    if problems:
        fail("the last value is not the basket snapshot: " + "; ".join(problems))

elif mode == "key-last-offset":
    key, expected = args
    mine = [record for record in records if record["key"] == key]
    if not mine:
        fail(f"no record is keyed {key}")
    if str(mine[-1]["offset"]) != expected:
        fail(f"the last record for {key} moved from offset {expected} to {mine[-1]['offset']}, "
             f"so a save that changed nothing published something")

elif mode == "print-key":
    mine = [record for record in records if record["key"] == args[0]]
    if not mine:
        fail(f"no record is keyed {args[0]}")
    print(mine[-1]["offset"])

elif mode == "print-key-count":
    print(sum(1 for record in records if record["key"] == args[0]))

else:
    fail(f"unknown claim {mode!r}")
PY
}

# A changed save must land a record: two saves that changed nothing would leave the snapshot claim proving
# an older record instead of the state the document just wrote.
check_changed_published() {
    [[ $after_key_count -gt $before_key_count ]] && return 0
    printf '%s: the topic still carries %s record(s) for %s though both saves changed the basket\n' \
        "$topic" "$before_key_count" "$basket_id" >&2
    return 1
}

check() {
    local description=$1
    shift
    if "$@" 2>"$claim_err"; then
        return 0
    fi
    failed_here=$((failed_here + 1))
    printf '  FAIL %s\n' "$description" >&2
    sed 's/^/       /' "$claim_err" >&2
    return 0
}

# The topic's compaction policy is not in the record stream: it is the topic's dynamic config, and it is
# what makes the topic a per-key snapshot store rather than a log. Parsed as the whole value, not as a
# substring: `cleanup.policy=compact,delete` also contains `cleanup.policy=compact`, and the describe
# output repeats the token inside `synonyms={…}`.
check_compacted() {
    local topic=$1 described
    described=$(kafka kafka-configs.sh --entity-type topics --entity-name "$topic" --describe 2>&1) ||
        die "describing topic $topic failed: $(printf '%s' "$described" | tail -1)"
    printf '%s\n' "$described" | python3 -c '
import sys

lines = [line.strip() for line in sys.stdin if line.strip().startswith("cleanup.policy=")]
if not lines:
    print("the topic carries no cleanup.policy of its own", file=sys.stderr)
    raise SystemExit(1)
value = lines[0].split()[0].split("=", 1)[1]
if value != "compact":
    print("cleanup.policy is %r, the topic must be compact" % value, file=sys.stderr)
    raise SystemExit(1)
' || {
        printf '%s\n' "$described" >&2
        return 1
    }
}

verdict() {
    local topic=$1 detail=$2
    failed=$((failed + failed_here))
    if [[ $failed_here -eq 0 ]]; then
        printf '%s: OK — %s\n' "$topic" "$detail"
    else
        printf '%s: FAIL — %d claim(s) failed\n' "$topic" "$failed_here"
    fi
    failed_here=0
}

# ── fulfillment: one order, one row, one record, and no second of either ─────────────────────
topic=fulfillment-process
prove_run --var "base_url:$fulfillment_url" --var "shopping_token:$shopping_token" \
    --var "order_hash:$order_hash" \
    --step "1. A new order is a changed save" "$fulfillment_doc"
processing_id=$(capture_of processingId) || die "the intake step captured no processingId" 1

check "the intake appended exactly one outbox row for the order" \
    outbox_expect fulfillment "$topic" "$processing_id" 1
check "the relay published the order's row" \
    outbox_drained fulfillment "$topic" "$processing_id"

read_topic "$topic"
check "one record for the new order" claim key-count "$processing_id" 1
check "the last record is keyed by processingId" claim last-key "$processing_id"
check "the last value is the order-intake snapshot" claim order-snapshot "$processing_id" "$order_hash"
before_offset=$(claim print-key "$processing_id" 2>/dev/null || true)

prove_run --var "base_url:$fulfillment_url" --var "shopping_token:$shopping_token" \
    --var "order_hash:$order_hash" --var "processingId:$processing_id" \
    --step "2. The same order is an unchanged save" "$fulfillment_doc"

check "the replay appended no outbox row — an unchanged save has no snapshot to publish" \
    outbox_expect fulfillment "$topic" "$processing_id" 1
check "the relay has nothing left for the order" \
    outbox_drained fulfillment "$topic" "$processing_id"

read_topic "$topic"
check "the replay published no second record" claim key-count "$processing_id" 1
if [[ -n $before_offset ]]; then
    check "the replay left the order's last record where it was" \
        claim key-last-offset "$processing_id" "$before_offset"
fi
check "the topic keeps one value per processingId" check_compacted "$topic"
verdict "$topic" "processingId=$processing_id, one row, one record, replay published nothing, cleanup.policy=compact"

# ── basket: a changed save publishes, an unchanged one does not ────────────────────────────────
topic=basket
prove_run --var "base_url:$basket_url" --var "customer_token:$customer_token" \
    --step "1. The basket exists on demand" "$basket_doc"
basket_id=$(capture_of basketId) || die "the basket step captured no basketId" 1

check "the relay has published everything for the basket so far" \
    outbox_drained shopping "$topic" "$basket_id"

read_topic "$topic"
before_key_count=$(claim print-key-count "$basket_id" 2>/dev/null || true)
before_key_count=${before_key_count:-0}
rows_before=$(outbox_rows shopping "$topic" "$basket_id") || die "cannot read the shopping outbox for $basket_id" 1
rows_before=${rows_before%%|*}

prove_run --var "base_url:$basket_url" --var "customer_token:$customer_token" \
    --var "basketId:$basket_id" \
    --step "2. A clear is a changed save" --step "3. An add is a changed save" "$basket_doc"

check "the two changed saves appended outbox rows" \
    outbox_at_least shopping "$topic" "$basket_id" "$((rows_before + 1))"
check "the relay published the changed saves" \
    outbox_drained shopping "$topic" "$basket_id"

read_topic "$topic"
after_rows=$(outbox_rows shopping "$topic" "$basket_id") || die "cannot read the shopping outbox for $basket_id" 1
after_key_count=$(claim print-key-count "$basket_id" 2>/dev/null || true)
after_key_count=${after_key_count:-0}
check "the changed saves published at least one record" check_changed_published
check "the last record is keyed by basketId" claim last-key "$basket_id"
check "the last value is the basket snapshot" claim basket-snapshot "$basket_id"
last_offset=$(claim print-key "$basket_id" 2>/dev/null || true)
last_key_count=$(claim print-key-count "$basket_id" 2>/dev/null || true)

prove_run --var "base_url:$basket_url" --var "customer_token:$customer_token" \
    --var "basketId:$basket_id" \
    --step "4. The same PATCH is an unchanged save" "$basket_doc"

check "the unchanged save appended no outbox row" \
    outbox_expect shopping "$topic" "$basket_id" "${after_rows%%|*}"
check "the relay has nothing left for the basket" \
    outbox_drained shopping "$topic" "$basket_id"

read_topic "$topic"
if [[ -n $last_key_count ]]; then
    check "the unchanged save published no record for the basket" claim key-count "$basket_id" "$last_key_count"
fi
if [[ -n $last_offset ]]; then
    check "the unchanged save left the basket's last record where it was" \
        claim key-last-offset "$basket_id" "$last_offset"
fi
check "the topic keeps one value per basketId" check_compacted "$topic"
verdict "$topic" "basketId=$basket_id, snapshot after the changed saves, unchanged save added no row and no record, cleanup.policy=compact"

if [[ $failed -gt 0 ]]; then
    printf 'prove-publications: %d claim(s) failed\n' "$failed"
    exit 1
fi
printf 'prove-publications: every publication claim holds\n'
