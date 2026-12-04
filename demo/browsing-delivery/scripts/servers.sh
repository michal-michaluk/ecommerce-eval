#!/usr/bin/env bash
# The two surfaces the demo needs, started detached so a shell teardown leaves them running.
#   storybook static build  127.0.0.1:6014   — the prototype gallery (DoD7)
#   evidence viewer         127.0.0.1:8099   — pretty-printed API answers, gate and runner output
# Stop with scripts/servers.sh stop.
set -euo pipefail
cd "$(dirname "$0")/../../.."

ROOT=$(pwd)
STORYBOOK="$ROOT/docs/specs/browsing-delivery/prototypes/.storybook/storybook-static"
RUN="$ROOT/demo/run/browsing-delivery"
mkdir -p "$RUN"

detach() { # detach <log> <command...>
  local log=$1; shift
  python3 -c 'import subprocess, sys
subprocess.Popen(sys.argv[2:], stdout=open(sys.argv[1], "w"), stderr=subprocess.STDOUT,
                 start_new_session=True)' "$log" "$@"
}

case "${1:-start}" in
  start)
    test -d "$STORYBOOK" || { echo "no static build — run: cd docs/specs/browsing-delivery/prototypes/.storybook && npm run build-storybook"; exit 1; }
    detach "$RUN/storybook-6014.log" python3 -m http.server 6014 --bind 127.0.0.1 --directory "$STORYBOOK"
    detach "$RUN/viewer-8099.log" python3 demo/browsing-delivery/serve.py
    sleep 2
    printf 'storybook=%s viewer=%s\n' \
      "$(curl -s -o /dev/null -w '%{http_code}' http://127.0.0.1:6014/)" \
      "$(curl -s -o /dev/null -w '%{http_code}' http://127.0.0.1:8099/goldens)"
    ;;
  stop)
    pkill -f 'http.server 6014' || true
    pkill -f 'browsing-delivery/serve.py' || true
    ;;
  *) echo "usage: $0 [start|stop]"; exit 2 ;;
esac
