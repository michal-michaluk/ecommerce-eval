#!/usr/bin/env python3
"""Evidence viewer for the browsing-delivery demo.

This increment has no product frontend, so the recorded surface is the live API and the
prototype gallery. Raw JSON in a tab scrolls the answer off screen, so this viewer renders
one answer per page, pretty-printed and held still, and streams the two commands whose
output is the observation (`verify-storybook.frames.cjs`, `prove-local.sh`).

    python3 demo/browsing-delivery/serve.py     # http://127.0.0.1:8099/

Every path is allowlisted: this is a demo surface, not an open proxy. The customer token is
read from `.agents/runtime/tokens.env` at request time and never written into a page.
"""

import html
import json
import re
import subprocess
import sys
import urllib.error
import urllib.request
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import parse_qs, urlparse

PORT = 8099
ROOT = Path(__file__).resolve().parents[2]
TOKENS = ROOT / ".agents/runtime/tokens.env"
SHOPPING = "http://127.0.0.1:8082"
PROVIDER = "http://127.0.0.1:8090"
STORYBOOK_DIR = ROOT / "docs/specs/browsing-delivery/prototypes/.storybook"
BROWSING_DIR = ROOT / "docs/specs/browsing-delivery"
BASKET_GOLDENS = ROOT / "docs/specs/basket/prototypes/basket-api.prove.md"

API_PATHS = {
    "/catalog/elektronika?page=1&sort=relevance",
    "/catalog/elektronika?page=99",
    "/catalog/elektronika?page=1&sort=most-liked",
    "/catalog/elektronika?page=1&page_size=120",
    "/search?q=iPhone+charger&page=1&sort=relevance",
    "/search?q=iPhone+charger&stan=nowe&page=1",
    "/search?q=iPhone+charger&stan=używane&page=1",
    "/search?q=&page=1",
    "/offers/17215270927?confirm_at=2026-12-02T17:40",
    "/offers/17215270927",
    "/offers/OUT-0001",
    "/offers/00000000000",
}
# the same two routes read without an Authorization header: the `401` step each contract states
ANON_PATHS = {"/catalog/elektronika?page=1", "/offers/17215270927"}
PROVIDER_PATHS = {
    "/offers/OUT-0001",
    "/delivery-time-configuration?country=PL",
    "/delivery-time-configuration?country=XX",
    "/search?q=iPhone+charger&stan=odnowione",
}

STYLE = """
:root { color-scheme: dark; }
* { box-sizing: border-box; }
body { margin: 0; background: #11141a; color: #e6e9ef;
  font: 15px/1.5 "SF Mono", "JetBrains Mono", Menlo, monospace; }
header { padding: 22px 32px 16px; border-bottom: 1px solid #2a2f3a;
  position: sticky; top: 0; background: #11141a; z-index: 1; }
.surface { color: #8b96a8; font-size: 13px; letter-spacing: .04em; text-transform: uppercase; }
.request { margin-top: 10px; font-size: 21px; color: #f2f5fa; word-break: break-all; }
.badge { display: inline-block; margin-left: 12px; padding: 3px 12px; border-radius: 999px;
  font-size: 16px; font-weight: 600; vertical-align: 2px; }
.ok { background: #12513a; color: #63e6a4; }
.refused { background: #53201f; color: #ff8a80; }
pre { margin: 0; padding: 20px 32px 32px; white-space: pre-wrap; word-break: break-word;
  font-size: 14px; line-height: 1.38; }
.k { color: #7fd1ff; } .s { color: #ffd479; } .n { color: #c792ea; } .b { color: #ff9e64; }
.out { padding: 20px 32px; }
.out div { white-space: pre-wrap; font-size: 15px; }
.out .pass { color: #63e6a4; }
footer { padding: 0 32px 28px; color: #8b96a8; font-size: 13px; }
"""


def render_json(text: str) -> str:
    escaped = html.escape(text)
    pattern = re.compile(
        r'"(?P<key>[^"\\]*(?:\\.[^"\\]*)*)"(?P<colon>\s*:)|"(?P<str>[^"\\]*(?:\\.[^"\\]*)*)"'
        r"|(?P<num>-?\d+(?:\.\d+)?)|(?P<lit>true|false|null)"
    )

    def mark(match: re.Match) -> str:
        if match.group("key") is not None:
            return f'<span class="k">"{match.group("key")}"</span>{match.group("colon")}'
        if match.group("str") is not None:
            return f'<span class="s">"{match.group("str")}"</span>'
        if match.group("num") is not None:
            return f'<span class="n">{match.group("num")}</span>'
        return f'<span class="b">{match.group("lit")}</span>'

    return pattern.sub(mark, escaped)


def page(surface: str, request: str, status: int, body: str) -> bytes:
    verdict = "ok" if 200 <= status < 300 else "refused"
    try:
        body = json.dumps(json.loads(body), indent=2, ensure_ascii=False)
    except json.JSONDecodeError:
        pass
    return f"""<!doctype html><meta charset="utf-8"><style>{STYLE}</style>
<header>
  <div class="surface">{html.escape(surface)}</div>
  <div class="request">{html.escape(request)}
    <span class="badge {verdict}">{status}</span></div>
</header>
<pre>{render_json(body)}</pre>
""".encode()


def stream_page(surface: str, command: str) -> bytes:
    return f"""<!doctype html><meta charset="utf-8"><style>{STYLE}</style>
<header>
  <div class="surface">{html.escape(surface)}</div>
  <div class="request">{html.escape(command)}</div>
</header>
<div class="out" id="out"></div>
<footer id="tail"></footer>
<script>
const out = document.getElementById('out');
const row = (line) => {{
  const d = document.createElement('div');
  d.textContent = line;
  if (line.includes('PASS') || line.includes('passed') || line.includes('QUALITY GATE'))
    d.className = 'pass';
  out.appendChild(d);
  window.scrollTo(0, document.body.scrollHeight);
}};
</script>
""".encode()


def token() -> str:
    if not TOKENS.exists():
        raise SystemExit(f"missing {TOKENS} — run `run-apps auth` first")
    for line in TOKENS.read_text().splitlines():
        if line.startswith("export SHOPPING_CUSTOMER_TOKEN="):
            return line.split("=", 1)[1].strip().strip("'\"")
    raise SystemExit("SHOPPING_CUSTOMER_TOKEN not in tokens.env")


def fetch(base: str, path: str, bearer: str | None) -> tuple[int, str]:
    request = urllib.request.Request(base + urllib.parse.quote(path, safe="/?=&+%:,."))
    if bearer:
        request.add_header("Authorization", "Bearer " + bearer)
    try:
        with urllib.request.urlopen(request, timeout=30) as response:
            return response.status, response.read().decode()
    except urllib.error.HTTPError as error:
        return error.code, error.read().decode()


def golden_facts() -> str:
    text = BASKET_GOLDENS.read_text()
    blocks = len(re.findall(r'"deliveryEstimates":\s*\[', text))
    dates = re.findall(r'"eta_date":\s*("?[^,\n]+)', text)
    dated = sum(1 for date in dates if date.strip() != "null")
    return json.dumps(
        {
            "document": "docs/specs/basket/prototypes/basket-api.prove.md",
            "deliveryEstimate goldens": blocks,
            "eta_date \"2026-12-03\"": dated,
            "eta_date null (OUT_OF_STOCK)": len(dates) - dated,
            "the retired range \"today+2 … today+4\"": text.count("today"),
            "confirm_at=2026-12-02T17:40 probes": len(
                re.findall(r"confirm_at=2026-12-02T17:40", text)
            ),
        },
        indent=2,
    )


class Handler(BaseHTTPRequestHandler):
    def log_message(self, *args):  # quiet: the recording is the log
        pass

    def send_page(self, payload: bytes, status: int = 200) -> None:
        self.send_response(status)
        self.send_header("Content-Type", "text/html; charset=utf-8")
        self.send_header("Content-Length", str(len(payload)))
        self.end_headers()
        self.wfile.write(payload)

    def stream(self, surface: str, command: str, argv: list[str], cwd: Path) -> None:
        self.send_response(200)
        self.send_header("Content-Type", "text/html; charset=utf-8")
        self.end_headers()
        self.wfile.write(stream_page(surface, command))
        process = subprocess.Popen(
            argv, cwd=cwd, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True
        )
        for line in process.stdout:
            self.wfile.write(
                b"<script>row(" + json.dumps(line.rstrip("\n")).encode() + b");</script>\n"
            )
            self.wfile.flush()
        process.wait()
        self.wfile.write(
            b"<script>row("
            + json.dumps(f"exit={process.returncode}").encode()
            + b");</script>\n"
        )
        self.wfile.flush()

    def do_GET(self):  # noqa: N802 — BaseHTTPRequestHandler's spelling
        parsed = urlparse(self.path)
        path = parse_qs(parsed.query).get("p", [""])[0]

        if parsed.path == "/api" and path in API_PATHS:
            status, body = fetch(SHOPPING, path, token())
            self.send_page(page("shopping service · 127.0.0.1:8082", "GET " + path, status, body))
        elif parsed.path == "/anon" and path in ANON_PATHS:
            status, body = fetch(SHOPPING, path, None)
            self.send_page(
                page("shopping service · no Authorization header", "GET " + path, status, body)
            )
        elif parsed.path == "/provider" and path in PROVIDER_PATHS:
            status, body = fetch(PROVIDER, path, None)
            self.send_page(
                page("mock-provider · 127.0.0.1:8090", "GET " + path, status, body)
            )
        elif parsed.path == "/gate":
            self.stream(
                "storybook quality gate · 127.0.0.1:6014",
                "node verify-storybook.frames.cjs http://localhost:6014 --flow flows.json",
                ["node", "verify-storybook.frames.cjs", "http://localhost:6014", "--flow", "flows.json"],
                STORYBOOK_DIR,
            )
        elif parsed.path == "/runner":
            self.stream(
                "the live contract · docs/specs/browsing-delivery",
                "./prototypes/prove-local.sh",
                ["./prototypes/prove-local.sh"],
                BROWSING_DIR,
            )
        elif parsed.path == "/goldens":
            self.send_page(
                page(
                    "basket goldens · rewritten with the range",
                    "grep deliveryEstimates / eta_date / today / confirm_at",
                    200,
                    golden_facts(),
                )
            )
        else:
            self.send_page(b"<!doctype html><h1>not a demo surface</h1>", 404)


if __name__ == "__main__":
    server = ThreadingHTTPServer(("127.0.0.1", PORT), Handler)
    print(f"evidence viewer on http://127.0.0.1:{PORT}/", file=sys.stderr)
    server.serve_forever()
