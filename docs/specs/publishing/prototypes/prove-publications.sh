#!/usr/bin/env bash
# Does each service publish its aggregate's snapshot — and is the publish a row that no longer exists?
#
# One `prove run` per phase of each contract (the REST half), then the outbox and the topic read back
# from inside the cluster (the half a REST assertion cannot see). It starts no service and never types
# a secret — the cluster must already be GREEN and the tokens come from
# `.agents/skills/run-apps/scripts/run-apps`.
#
#   prove-publications.sh [--help]
#
# The transport is CDC: `cli/pgoutbox` decodes each service database's WAL through its own replication
# slot and publishes every `INSERT` on `outbox` — topic from the row's `topic`, key from `msg_key`,
# value = the `payload` bytes, a NULL payload as a Kafka tombstone. The service writes the row and
# deletes it in the same transaction (`tools.Outbox.writeThenForget`), so **the table is empty after
# every commit** and its row count proves nothing about publication. Two consequences drive this gate:
#
#   * "did the save publish?" is answered on the topic, never on the table, and only after the sidecar
#     is proved to be done with the call: the gate writes a **fence** row of its own after the call and
#     waits for that row's record to arrive on its own topic. One sidecar publishes one topic through
#     one producer, in offset order, so the fence's arrival means everything committed before it is
#     published — including a save that wrote nothing. (The slot's `confirmed_flush_lsn` cannot say
#     that: pgoutput sends no transaction that has no change to the publication, so an unchanged save
#     produces no commit to acknowledge and the slot never moves.)
#   * "did the delete run?" is answered on the table, and it is the only claim the empty table can
#     still make: a row left behind means the service's own delete did not run.
#
# Why one `prove run` per phase: "an unchanged save publishes nothing" is an absence, and an absence is
# only observable between two calls. Each document names its steps so the gate can select them
# (`--step '<heading>'`), read back, and run the next phase — a capture lives only for the rest of its
# own file, so the second run rebinds the aggregate id from `--var`.
#
# A tombstone has one REST route after all: a confirmed order archives its basket, and the archive save
# writes a NULL payload (`CheckoutProcessService.ordered` → `BasketArchiveService` → `KafkaIntegration`), so
# the basket section ends with that flow — `basket-archive-publication.prove.md` — and reads the tombstone
# off the aggregate's own topic. What is still **transport-level, not a publication contract** is the last
# case: it inserts a row with a NULL payload into fulfillment's database by hand, to show the tombstone and
# an empty payload side by side. Fences, the scratch tombstone and the empty-payload contrast all live on
# one topic of the gate's own, with their own keys, so the vertical scenarios never see them.
#
# A token travels on `prove`'s argv and is visible in `ps` for the length of a run; prove's JSON report
# carries no request headers, which is why replaying a failed report on stderr leaks nothing.
#
# Exit: 0 every claim held, 1 a claim failed, 2 the environment is not ready (cluster, tokens, prove,
# broker, database, slot).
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
archive_doc="$here/basket-archive-publication.prove.md"
fulfillment_url=http://127.0.0.1:8081
basket_url=http://127.0.0.1:8082
broker_bin=/opt/kafka/bin
broker=localhost:9092
scratch_topic=publication-gate
catchup_deadline=${PROVE_PUBLICATIONS_CATCHUP:-60}

tmp=$(mktemp -d)
report=$tmp/prove.json
records=$tmp/records.json
topic_err=$tmp/topic.err
claim_err=$tmp/claim.err
claims=0
failed=0
log_dir_path=

die() {
    printf 'prove-publications: %s\n' "$1" >&2
    exit "${2:-2}"
}

usage() {
    cat <<'EOF'
usage: prove-publications.sh [--help]

Runs every publication contract against the live cluster, then reads each aggregate's outbox and topic:

  fulfillment-process  POST /orders (201), then the same order again (200): the row the first call
                       wrote is gone from `outbox`, the topic's last record is keyed by the
                       processingId it answered with and carries the intake snapshot, and the replay
                       adds neither a row nor a record.
  basket               GET /baskets (creates on demand), clear, add a line, then the same PATCH again:
                       no outbox row survives any of them, the last record is the snapshot after the
                       add, and the repeat publishes nothing.
  basket-archive       the same basket, handed over, given a delivery and a recipient, then confirmed:
                       the order archives it, no outbox row survives, and the topic's last record for
                       that basketId is a tombstone (valueSize -1) on a compacted topic.
  publication-tombstone  transport-level, no REST route: a NULL payload inserted into fulfillment's
                       outbox is a Kafka tombstone (valueSize -1), and an empty payload is not
                       (valueSize 0) — on the gate's own topic, with its own scratch keys.

One `OK`/`FAIL` line per claim; a failed claim prints its reason underneath. Exit: 0 all claims held,
1 a claim failed, 2 the environment is not ready. Requires `run-apps deploy`: this starts nothing.
EOF
}

case ${1:-} in
--help | -h)
    usage
    exit 0
    ;;
*) ;;
esac

# ── claims ────────────────────────────────────────────────────────────────────────────────────
pass() {
    claims=$((claims + 1))
    printf 'OK   %s  %s\n' "$1" "$2"
}

fail() {
    claims=$((claims + 1))
    failed=$((failed + 1))
    printf 'FAIL %s  %s\n' "$1" "$2" >&2
    shift 2
    [ $# -eq 0 ] || printf '%s\n' "$@" | sed 's/^/       /' >&2
}

# `check <id> <description> <command…>`: the command exits 0 when the claim holds and prints a quotable
# reason when it does not. A failure is recorded and the run continues, so one run reports every claim
# of both aggregates.
check() {
    local id=$1 description=$2 reason
    shift 2
    if reason=$("$@" 2>&1); then
        pass "$id" "$description"
        return 0
    fi
    [ -n "$reason" ] || reason="(no reason given)"
    fail "$id" "$description" "$reason"
    return 0
}

# A claim every later claim depends on: that failure ends the run, so the report is not a list of its
# consequences.
require() {
    local before=$failed
    check "$@"
    [ "$failed" = "$before" ] || finish
}

finish() {
    if [ "$failed" -gt 0 ]; then
        printf '\nprove-publications: %d of %d claim(s) failed\n' "$failed" "$claims"
        exit 1
    fi
    printf '\nprove-publications: %d of %d claim(s) hold\n' "$claims" "$claims"
    exit 0
}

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
run_id="$(date -u +%Y%m%dT%H%M%SZ)-$$"
order_hash="sha256:publication-$run_id"
# The scratch keys of the tombstone case: inside [A-Za-z0-9._:-] so they can be interpolated into SQL
# and matched in the record reader, and fresh per run so an older record of the same key never answers.
scratch_null="tombstone-$run_id"
scratch_empty="empty-$run_id"

pod_of() {
    kubectl --kubeconfig "$kubeconfig" -n catalog get pod -l "app=$1" \
        -o jsonpath='{.items[0].metadata.name}' 2>/dev/null || true
}

kafka_pod=$(pod_of kafka)
[[ -n $kafka_pod ]] || die "no kafka pod in namespace catalog — '$run_apps_label deploy' installs it"
postgres_pod=$(pod_of postgresql)
[[ -n $postgres_pod ]] || die "no postgres pod in namespace catalog — '$run_apps_label deploy' installs it"

# The tombstone case writes rows by hand; whatever happens, they do not outlive the run.
cleanup() {
    psql_q fulfillment "delete from outbox where topic = '$scratch_topic'" >/dev/null 2>&1 || true
    psql_q shopping "delete from outbox where topic = '$scratch_topic'" >/dev/null 2>&1 || true
    rm -rf "$tmp"
}
trap cleanup EXIT


# Every one of these tools is a JVM inside the broker's 1 GiB pod, and the broker itself already asks for
# 512 MiB: a default heap per read ends as `exit code 137` (OOM-killed) half-way through the gate.
kafka_exec() {
    kubectl --kubeconfig "$kubeconfig" -n catalog exec "$kafka_pod" -- \
        env KAFKA_HEAP_OPTS=-Xmx192m "$@"
}

kafka() {
    kafka_exec "$broker_bin/$1" --bootstrap-server "$broker" "${@:2}"
}

psql_q() {
    kubectl --kubeconfig "$kubeconfig" -n catalog exec "$postgres_pod" -- \
        psql -U postgres -d "$1" -tAc "$2"
}

# The gate's own topic: the fences arrive here, and so do the tombstone and the empty payload. Created
# before the first fence and never read by a publication contract, and compact because a tombstone only
# deletes in a compacted topic.
kafka kafka-topics.sh --create --if-not-exists --topic "$scratch_topic" --partitions 1 \
    --replication-factor 1 --config cleanup.policy=compact >/dev/null 2>"$claim_err" ||
    die "cannot create the gate's own topic $scratch_topic: $(head -2 "$claim_err")"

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

# ── the stream: what the sidecar has acknowledged, not what the table still holds ──────────────
# One line for a key: how many `outbox` rows carry it. The services delete the row in the same
# transaction as the business change, so a non-zero count is a bug in their own write path — it is the
# only thing the table can still prove, and it is what "the delete ran" means.
outbox_rows() {
    local db=$1 key=$2 count
    case $key in
    '' | *[!A-Za-z0-9._:-]*)
        printf 'refusing to interpolate a key outside [A-Za-z0-9._:-]: %q\n' "$key" >&2
        return 1
        ;;
    esac
    count=$(psql_q "$db" "select count(*) from outbox where msg_key = '$key'") || return 1
    printf '%s\n' "$count"
}

outbox_empty() {
    local db=$1 key=$2 rows
    rows=$(outbox_rows "$db" "$key") || return 1
    [[ $rows == 0 ]] && return 0
    printf '%s: %s outbox row(s) still carry %s — the service deletes its row in the same transaction, so the delete did not run\n' \
        "$db" "$rows" "$key" >&2
    return 1
}

# ── the fence: how the gate knows the sidecar is done with a call ─────────────────────────────
# One row of the gate's own, written *after* the call, whose record must appear on the gate's own topic
# before any claim is made about that call. One sidecar publishes one topic through one producer, in
# offset order, so the fence's arrival proves that everything committed before it has been published —
# including a save that wrote nothing at all.
#
# `pg_replication_slots.confirmed_flush_lsn` cannot serve as that signal, and it is worth saying why:
# pgoutput sends no transaction that has no change to the publication, so a save that changes nothing
# produces no commit to acknowledge and the slot never moves. Its lag is a health reading (see
# `pgoutbox.sh status`), not an end-of-call marker.
fence() {
    local db=$1 label=$2 key deadline
    key="fence-$label-$run_id"
    psql_q "$db" "insert into outbox (topic, msg_key, payload)
                  values ('$scratch_topic', '$key', '{\"fence\":\"$label\"}'::bytea)" >/dev/null || {
        printf 'cannot write the fence row for %s into %s.outbox\n' "$label" "$db" >&2
        return 1
    }
    deadline=$((SECONDS + catchup_deadline))
    while :; do
        read_topic "$scratch_topic" "$records"
        if claim print-key "$key" >/dev/null 2>&1; then return 0; fi
        if [ "$SECONDS" -ge "$deadline" ]; then
            printf 'the fence %s did not reach %s after %ss — the sidecar is not publishing (is %s up?)\n' \
                "$key" "$scratch_topic" "$catchup_deadline" \
                "cli/pgoutbox/scripts/pgoutbox.sh $db" >&2
            return 1
        fi
        sleep 1
    done
}

# ── topics ────────────────────────────────────────────────────────────────────────────────────
# Every record of one single-partition topic into $2: [{"offset", "key", "valueSize", "payload", "json"}].
#
# The reader is `kafka-dump-log`, not the console consumer, because the console consumer cannot tell a
# tombstone from an empty value: it prints nothing for either. The log dump states it — `valueSize: -1`
# is a null value, `valueSize: 0` a zero-length one — so one reader answers both the snapshot claims and
# the tombstone claim, and a tombstone on a vertical topic would be seen instead of skipped.
#
# The log directory is asked of the broker rather than assumed, and every segment is read in offset
# order: `--print-data-log` prints one record per line, with the payload appended after ` payload: `.
# The broker keeps one log directory for every topic; it is asked once and then reused, because each
# question is a JVM.
topic_log_dir() {
    if [ -z $log_dir_path ]; then
        log_dir_path=$(kafka kafka-log-dirs.sh --describe 2>"$topic_err" |
            python3 -c '
import json, sys

# The tool prints its progress on stdout before the report, so the report is the last JSON line.
lines = [line for line in sys.stdin if line.lstrip().startswith("{")]
if not lines:
    raise SystemExit(1)
for broker in json.loads(lines[-1]).get("brokers", []):
    for entry in broker.get("logDirs", []):
        if entry.get("logDir"):
            print(entry["logDir"])
            raise SystemExit(0)
raise SystemExit(1)
') || die "cannot ask the broker for its log directory: $(head -2 "$topic_err")"
    fi
    printf '%s' "$log_dir_path"
}

read_topic() {
    local topic=$1 out=$2 log_dir segments
    log_dir=$(topic_log_dir)
    segments=$(kafka_exec ls "$log_dir/$topic-0" 2>"$topic_err" |
        grep '\.log$' | sort | sed "s|^|$log_dir/$topic-0/|" | paste -sd, -) ||
        die "cannot list the segments of $topic: $(head -2 "$topic_err")"
    [[ -n $segments ]] || die "topic $topic-0 holds no segment files in $log_dir"

    kafka_exec "$broker_bin/kafka-dump-log.sh" --files "$segments" --print-data-log >"$tmp/dump.out" 2>"$topic_err" ||
        die "dumping $topic failed: $(head -2 "$topic_err")"
    python3 - "$tmp/dump.out" "$out" <<'PY' || die "the $topic dump is not the expected '| offset: … valueSize: …' shape"
import json, re, sys

source, target = sys.argv[1], sys.argv[2]
OFFSET = re.compile(r"\boffset: (-?\d+)")
KEY_SIZE = re.compile(r"\bkeySize: (-?\d+)")
VALUE_SIZE = re.compile(r"\bvalueSize: (-?\d+)")
records = []
with open(source, errors="replace") as handle:
    for line in handle:
        if not line.startswith("| "):
            continue
        fields = (OFFSET.search(line), KEY_SIZE.search(line), VALUE_SIZE.search(line))
        if not all(fields):
            print("unexpected dump line: %r" % line[:200], file=sys.stderr)
            raise SystemExit(1)
        rest = line.split(" headerKeys: ", 1)[-1]
        key, _, payload = rest.partition(" payload: ")
        key = key.split(" key: ", 1)[1] if " key: " in key else ""
        key = key.rstrip("\n")
        payload = payload.rstrip("\n")
        value_size = int(fields[2].group(1))
        if value_size == 0:
            payload = ""
        record = {"offset": int(fields[0].group(1)), "key": key, "valueSize": value_size,
                  "payload": payload if value_size > 0 else None, "json": None}
        if record["payload"] is not None:
            try:
                record["json"] = json.loads(record["payload"])
            except ValueError:
                record["json"] = None
        records.append(record)
json.dump(records, open(target, "w"))
PY
}

# ── claims over one topic snapshot ───────────────────────────────────────────────────────────
# `claim <mode> [args]` reads the snapshot `read_topic` just took and exits non-zero with a quotable
# reason when the claim does not hold. `print-*` modes print a sample instead of claiming, so the gate
# can compare a topic before and after a save.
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


def for_key(key):
    return [record for record in records if record["key"] == key]


def last_for_key(key):
    mine = for_key(key)
    if not mine:
        fail(f"no record is keyed {key}")
    return mine[-1]


def snapshot(record, mode_name):
    payload = record["json"]
    if not isinstance(payload, dict):
        fail(f"{mode_name}: the last value is not a JSON snapshot: {record['payload']!r}"[:400])
    return payload


if mode == "last-key":
    if last is None:
        fail("the topic is empty")
    if last["key"] != args[0]:
        fail(f"the last record is keyed {last['key']!r}, the aggregate is {args[0]!r}")

elif mode == "count-for-key":
    key, expected = args
    count = len(for_key(key))
    if count != int(expected):
        fail(f"{count} record(s) keyed {key}, expected {expected} (offsets: "
             f"{[r['offset'] for r in for_key(key)]})")

elif mode == "count-at-least":
    key, floor = args
    count = len(for_key(key))
    if count < int(floor):
        fail(f"{count} record(s) keyed {key}, expected at least {floor} — a changed save must publish")

elif mode == "null-value":
    record = last_for_key(args[0])
    if record["valueSize"] != -1:
        fail(f"the last record for {args[0]} has valueSize {record['valueSize']}, "
             f"a tombstone is -1 (value: {record['payload']!r})"[:400])

elif mode == "empty-value":
    record = last_for_key(args[0])
    if record["valueSize"] != 0:
        fail(f"the last record for {args[0]} has valueSize {record['valueSize']}, "
             f"an empty value is 0 (value: {record['payload']!r})"[:400])

elif mode == "order-snapshot":
    key, order_hash = args
    payload = snapshot(last_for_key(key), "the last value is not the order-intake snapshot")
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
    payload = snapshot(last_for_key(key), "the last value is not the basket snapshot")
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
    record = last_for_key(key)
    if str(record["offset"]) != expected:
        fail(f"the last record for {key} moved from offset {expected} to {record['offset']}, "
             f"so a save that changed nothing published something")

elif mode == "print-key":
    print(last_for_key(args[0])["offset"])

elif mode == "print-key-count":
    print(len(for_key(args[0])))

else:
    fail(f"unknown claim {mode!r}")
PY
}

# The topic's compaction policy is not in the record stream: it is the topic's dynamic config, and it is
# what makes the topic a per-key snapshot store rather than a log — and what makes a tombstone delete.
# Parsed as the whole value, not as a substring: `cleanup.policy=compact,delete` also contains
# `cleanup.policy=compact`, and the describe output repeats the token inside `synonyms={…}`.
check_compacted() {
    local topic=$1 described
    described=$(kafka kafka-configs.sh --entity-type topics --entity-name "$topic" --describe 2>&1) ||
        { printf 'describing topic %s failed: %s\n' "$topic" "$(printf '%s' "$described" | tail -1)" >&2; return 1; }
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

# ── fulfillment: one order, one record, no row, and no second of either ───────────────────────
printf '\n== fulfillment-process (publication contract) ==\n'
topic=fulfillment-process
prove_run --var "base_url:$fulfillment_url" --var "shopping_token:$shopping_token" \
    --var "order_hash:$order_hash" \
    --step "1. A new order is a changed save" "$fulfillment_doc"
pass FUL-1 "prove step 1: a new order is a changed save (201, processingId captured)"
processing_id=$(capture_of processingId) || die "the intake step captured no processingId" 1

require FUL-2 "the sidecar published everything before the order's commit" fence fulfillment intake
check FUL-3 "the order left no row in fulfillment's outbox — the service deleted it in the same transaction" \
    outbox_empty fulfillment "$processing_id"

read_topic "$topic" "$records"
check FUL-4 "the last record on $topic is keyed by the processingId" \
    claim last-key "$processing_id"
check FUL-5 "the last value is the order-intake snapshot of that order" \
    claim order-snapshot "$processing_id" "$order_hash"
check FUL-6 "$topic keeps one value per processingId" check_compacted "$topic"
# The baseline of the replay claim, and a precondition of the run rather than a claim: if it cannot be
# read back the snapshot is inconsistent, and a run that quietly skipped the baseline could report every
# claim holding while never testing that the replay published nothing.
before_offset=$(claim print-key "$processing_id" 2>"$claim_err") ||
    die "the last offset of $processing_id could not be read back although its record is on the topic: $(cat "$claim_err")" 1

prove_run --var "base_url:$fulfillment_url" --var "shopping_token:$shopping_token" \
    --var "order_hash:$order_hash" --var "processingId:$processing_id" \
    --step "2. The same order is an unchanged save" "$fulfillment_doc"
pass FUL-7 "prove step 2: the same order is an unchanged save (200, same aggregate)"

require FUL-8 "the sidecar published everything before the replay's commit" fence fulfillment replay
check FUL-9 "the replay left no row in fulfillment's outbox" \
    outbox_empty fulfillment "$processing_id"
read_topic "$topic" "$records"
check FUL-10 "the replay published no second record — the key's last offset is still $before_offset" \
    claim key-last-offset "$processing_id" "$before_offset"

# ── basket: a changed save publishes, an unchanged one does not ────────────────────────────────
printf '\n== basket (publication contract) ==\n'
topic=basket
prove_run --var "base_url:$basket_url" --var "customer_token:$customer_token" \
    --step "1. The basket exists on demand" "$basket_doc"
pass BAS-1 "prove step 1: the basket exists on demand (200, basketId captured)"
basket_id=$(capture_of basketId) || die "the basket step captured no basketId" 1

require BAS-2 "the sidecar published everything before the basket's creation" fence shopping created
check BAS-3 "the creation left no row in shopping's outbox" outbox_empty shopping "$basket_id"

read_topic "$topic" "$records"
before_key_count=$(claim print-key-count "$basket_id" 2>"$claim_err") ||
    die "cannot count the records keyed $basket_id before the changed saves: $(cat "$claim_err")" 1

prove_run --var "base_url:$basket_url" --var "customer_token:$customer_token" \
    --var "basketId:$basket_id" \
    --step "2. A clear is a changed save" --step "3. An add is a changed save" "$basket_doc"
pass BAS-4 "prove steps 2-3: a clear and an add are changed saves (200 each)"

require BAS-5 "the sidecar published everything before both saves" fence shopping changed
check BAS-6 "neither save left a row in shopping's outbox" outbox_empty shopping "$basket_id"

read_topic "$topic" "$records"
after_key_count=$(claim print-key-count "$basket_id" 2>"$claim_err") ||
    die "cannot count the records keyed $basket_id after the changed saves: $(cat "$claim_err")" 1
check BAS-7 "the changed saves published at least one new record ($before_key_count → $after_key_count)" \
    claim count-at-least "$basket_id" "$((before_key_count + 1))"
check BAS-8 "the last record on $topic is keyed by the basketId" claim last-key "$basket_id"
check BAS-9 "the last value is the basket snapshot after the add" claim basket-snapshot "$basket_id"
check BAS-10 "$topic keeps one value per basketId" check_compacted "$topic"
last_offset=$(claim print-key "$basket_id" 2>"$claim_err") ||
    die "the last offset of $basket_id could not be read back although its record is on the topic: $(cat "$claim_err")" 1

prove_run --var "base_url:$basket_url" --var "customer_token:$customer_token" \
    --var "basketId:$basket_id" \
    --step "4. The same PATCH is an unchanged save" "$basket_doc"
pass BAS-11 "prove step 4: the same PATCH is an unchanged save (200, identical body)"

require BAS-12 "the sidecar published everything before the unchanged save" fence shopping unchanged
check BAS-13 "the unchanged save left no row in shopping's outbox" outbox_empty shopping "$basket_id"
read_topic "$topic" "$records"
check BAS-14 "the unchanged save published no record for the basket" \
    claim count-for-key "$basket_id" "$after_key_count"
check BAS-15 "the unchanged save left the basket's last record where it was" \
    claim key-last-offset "$basket_id" "$last_offset"

# ── basket archive: the one save that publishes no snapshot ────────────────────────────────────
# The route that reaches it is a confirmed order: `CheckoutProcessService.ordered` hands the basket to
# `BasketArchiveService`, whose save moves the state to `archived`, and `KafkaIntegration` reads the state
# off that snapshot and calls `outbox.delete` — a row whose payload is NULL, which the sidecar publishes as
# a Kafka tombstone. So this half of the section drives `basket-archive-publication.prove.md` up to the
# `201` and then reads the aggregate's own topic: the archive is a save like any other, and the record it
# leaves is a deletion rather than a snapshot.
printf '\n== basket archive (publication contract) ==\n'
topic=basket
prove_run --var "base_url:$basket_url" --var "customer_token:$customer_token" \
    --step "1. The basket exists on demand" \
    --step "2. An empty basket is what the order starts from" \
    --step "3. One line is what the order carries" \
    --step "4. The handover opens the checkout" \
    --step "5. The delivery is chosen" \
    --step "6. The recipient completes the guard" \
    --step "7. KUPUJĘ I PŁACZĘ — the order is placed and the basket is archived" \
    "$archive_doc"
pass ARC-1 "prove steps 1-7: a confirmed order archives its basket (201, confirmedBasketId captured)"
confirmed_basket_id=$(capture_of confirmedBasketId) || die "the confirmation captured no confirmedBasketId" 1

require ARC-2 "the sidecar published everything before the archive's commit — the tombstone is on the topic" \
    fence shopping archived
check ARC-3 "the archive left no row in shopping's outbox — a tombstone is a NULL payload, not a kept row" \
    outbox_empty shopping "$confirmed_basket_id"
read_topic "$topic" "$records"
check ARC-4 "the archive published a tombstone: the last record for that basket has valueSize -1" \
    claim null-value "$confirmed_basket_id"
check ARC-5 "the tombstone is keyed by the basketId the confirmation answered with" \
    claim last-key "$confirmed_basket_id"
check ARC-6 "$topic keeps one value per basketId" check_compacted "$topic"

# ── tombstone: the sidecar, not a REST route ──────────────────────────────────────────────────
# A NULL payload on a topic of the gate's own: the same tombstone `basket-archive-publication.prove.md` has
# just produced on `basket`, next to an empty payload that is **not** one, because the console consumer
# cannot tell the two apart and a reader that guessed would pass a broken sidecar. Its own topic and its own
# scratch keys, so no vertical scenario ever reads it, and the rows are removed again at the end (deleting a
# row publishes nothing — only an INSERT does).
printf '\n== %s (transport, not a publication contract) ==\n' "$scratch_topic"
check TMB-1 "$scratch_topic is compact, so a tombstone deletes the key" check_compacted "$scratch_topic"

psql_q fulfillment "insert into outbox (topic, msg_key, payload) values
    ('$scratch_topic', '$scratch_null', null),
    ('$scratch_topic', '$scratch_empty', ''::bytea)" >/dev/null ||
    die "cannot insert the tombstone and empty-payload rows into fulfillment's outbox"

require TMB-2 "the sidecar published everything before the scratch inserts" fence fulfillment tombstone
topic=$scratch_topic
read_topic "$topic" "$records"
check TMB-3 "a NULL payload became a Kafka tombstone (valueSize -1) keyed $scratch_null" \
    claim null-value "$scratch_null"
check TMB-4 "an empty payload is not a tombstone (valueSize 0) keyed $scratch_empty" \
    claim empty-value "$scratch_empty"

finish
