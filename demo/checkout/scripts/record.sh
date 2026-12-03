#!/usr/bin/env bash
# Records demo/checkout/terminal-demo.yaml to demo/checkout/checkout.webm and embeds one chapter per acceptance
# scenario into demo/checkout/checkout.chapters.mkv.
#
# One command, no hand-typed secret and no hand-edited chapter time: the tokens come from the run-apps skill, the
# three values the recorded commands address the checkout by come from demo/checkout/scripts/prepare.sh, and the
# chapter boundaries are measured off the recording itself — the player highlights the active scenario in the
# outline, and the accent strip of that outline moves exactly once per chapter.
#
#   demo/checkout/scripts/record.sh
#
# Requires ffmpeg + ffprobe on PATH and a GREEN `.agents/skills/run-apps` cluster (scripts/prepare.sh fails loudly
# when it is not).
set -euo pipefail

here=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
root=$(cd -- "$here/../../.." && pwd)
demo=$here/..
player=$root/../../cli/terminal-demo/target/release/terminal-demo
frames=1000

[[ -x $player ]] || {
    printf 'record: %s is not built — `just build` in cli/terminal-demo\n' "$player" >&2
    exit 1
}

"$here/prepare.sh"

set -a
# shellcheck disable=SC1091
. "$demo/run/state.env"
set +a
CUSTOMER=$(grep -m 1 '^export SHOPPING_CUSTOMER_TOKEN=' "$root/.agents/runtime/tokens.env" |
    sed "s/^export SHOPPING_CUSTOMER_TOKEN=//; s/^'//; s/'$//")
export CUSTOMER
export SHELL=/bin/bash
export PS1='$ '
export BASH_SILENCE_DEPRECATION_WARNING=1
export PATH="$here:$PATH"

rm -rf "$demo/run/frames"
mkdir -p "$demo/run/frames"

started=$(python3 -c 'import time; print(time.time())')
"$player" --headless --yaml "$demo/terminal-demo.yaml" --out-dir "$demo/run/frames" \
    --fps 8 --frames "$frames" 2>&1 | tee "$demo/run/player.log"
# The player renders first and writes the frames afterwards, so the first PNG's mtime marks the end of playback —
# the span `started` … `frame_0000` is the wall clock the timeline actually took.
captured=$(find "$demo/run/frames" -name 'frame_*.png' | wc -l | tr -d ' ')
read -r rate playback <<<"$(python3 -c "import os; playback = os.path.getmtime('$demo/run/frames/frame_0000.png') - $started; print(round($captured / playback, 4), round(playback, 1))")"
printf 'record: %s frames over a %ss playback → %s fps (the player samples what it can render)\n' \
    "$captured" "$playback" "$rate"

ffmpeg -y -v error -framerate "$rate" -i "$demo/run/frames/frame_%04d.png" \
    -vf "pad=ceil(iw/2)*2:ceil(ih/2)*2" -c:v libvpx-vp9 -b:v 0 -crf 32 -cpu-used 5 \
    -pix_fmt yuv420p "$demo/checkout.webm"

python3 - "$demo/run/player.log" "$demo/checkout.webm" "$demo/chapters.json" <<'EOF'
import json, re, subprocess, sys

log, video, out = sys.argv[1], sys.argv[2], sys.argv[3]

titles = [title.strip() for _, title in
          re.findall(r"^\s*([0-9.]+)s\s{2}(.+)$", open(log).read(), re.M)]
if not titles:
    sys.exit("record: the player printed no chapter timeline — see demo/run/player.log")

probe = lambda *args: subprocess.run(["ffprobe", "-v", "error", *args, video],
                                     capture_output=True, text=True, check=True).stdout.strip()
duration = float(probe("-show_entries", "format=duration", "-of", "default=nw=1:nk=1"))
num, den = (float(x) for x in probe("-select_streams", "v:0", "-show_entries", "stream=r_frame_rate",
                                    "-of", "default=nw=1:nk=1").split("/"))
fps = num / den

# The outline's accent strip: `scale=1:88` averages the 40 px column into 88 brightness values, one per row of
# the outline. The strip is black except for the active scenario's marker, so it changes exactly when the player
# hands the outline to the next scenario.
raw = subprocess.run(["ffmpeg", "-v", "error", "-i", video, "-vf", "crop=40:1408:0:0,scale=1:88",
                      "-f", "rawvideo", "-pix_fmt", "gray", "-"], capture_output=True, check=True).stdout
strip, boundaries, previous = len(raw) // 88, [], None
for frame in range(strip):
    row = raw[frame * 88:(frame + 1) * 88]
    if previous is not None and sum(abs(a - b) for a, b in zip(row, previous)) / 88 > 0.3:
        boundaries.append(round(frame / fps, 3))
    previous = row

if len(boundaries) != len(titles):
    sys.exit(f"record: the video shows {len(boundaries)} chapter highlights at {boundaries}, the script "
             f"declares {len(titles)} — re-record")

json.dump({"title": "Checkout — four routes, one order", "durationSec": round(duration, 3),
           "chapters": [{"title": t, "t": b} for t, b in zip(titles, boundaries)]},
          open(out, "w"), indent=2, ensure_ascii=False)
print(f"record: {len(titles)} chapters at {boundaries} over {duration:.1f}s")
EOF

node "$HOME/.agents/skills/demo/references/embed-chapters.mjs" \
    "$demo/checkout.webm" "$demo/chapters.json" "$demo/checkout.chapters.mkv"

# One frame per chapter, from the final video, so the take's content is checked at every boundary instead of
# trusted: the player reports exit 0 whatever its commands answer, and the chapter count alone cannot say
# whether a request was refused.
mkdir -p "$demo/run/check"
rm -f "$demo/run/check"/*.png
python3 - "$demo/chapters.json" >"$demo/run/check/chapters.txt" <<'EOF'
import json, sys

chapters = json.load(open(sys.argv[1]))["chapters"]
for number, chapter in enumerate(chapters, 1):
    end = chapters[number]["t"] if number < len(chapters) else chapter["t"] + 10
    print(number, f"{chapter['t'] + 1:.2f}", f"{chapter['t'] + 0.8 * (end - chapter['t']):.2f}")
EOF
while read -r number boundary middle; do
    for at in "$boundary:$number-boundary" "$middle:$number-content"; do
        ffmpeg -y -v error -ss "${at%%:*}" -i "$demo/checkout.chapters.mkv" -frames:v 1 \
            -vf "scale=1400:-1" "$demo/run/check/${at##*:}.png"
    done
done <"$demo/run/check/chapters.txt"
printf 'record: %s chapter frames in %s — read one to see what its chapter shows\n' \
    "$(find "$demo/run/check" -name '*.png' | wc -l | tr -d ' ')" "$demo/run/check"
