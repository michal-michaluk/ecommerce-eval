# Acceptance scenarios — browsing and delivery

Seven scenarios, one per chapter of [`browsing-delivery.chapters.mkv`](browsing-delivery.chapters.mkv), derived from
[`spec.md`](../../docs/specs/browsing-delivery/spec.md) §Prove Definition of Done rows `DoD5`–`DoD9`. The statuses each
chapter must show are the ones [`prove-of-done.md`](../../docs/specs/browsing-delivery/prove-of-done.md) observed on the
same contract; the bodies behind them are the goldens of the element documents
(`prototypes/{catalog,search,offer}-api.prove.md`, `09-mock-provider.md`) and the **live** cluster (`run-apps` verdict
GREEN, `shopping` 1/1 on `127.0.0.1:8082`, `mock-provider` on `127.0.0.1:8090`) — `prove-of-done.md` states statuses for
these rows, not bodies, so the numbers are read from the element documents and the cluster, never from memory.

**There is no product frontend in this increment.** The two surfaces a viewer can see are the live API and the low-fi
prototype gallery in [`prototypes/.storybook`](../../docs/specs/browsing-delivery/prototypes/.storybook) (9 stories,
4 flows, served on `6014`). A raw JSON answer scrolls its own `eta` block out of the frame, so the API chapters go
through [`serve.py`](serve.py) — a read-only viewer on `127.0.0.1:8099` that pretty-prints one live answer per page,
holds the cluster's own status code beside it, and streams the two commands whose output *is* the observation. Its path
list is an allowlist, and it reads the customer token from `.agents/runtime/tokens.env` at request time, so no token
reaches an artifact or the video. `/anon` reads the same routes with **no** `Authorization` header — that is how the
`401` step of each route is shown.

1. **The catalog route: its pages, a page past the end, a read without a token** — `200` with `total 2000`, `pages 34`,
   `page_size 60`, `item_count 2` and the two seeded rows; `sort=most-liked` leaves the order default
   (`state listed_default_order`); `page_size=120` answers `pages 17`; `page=99` is refused
   `404 PAGE_OUT_OF_RANGE {page 99, pages 34}`; the same route without a token is `401` (DoD5, catalog steps 1–5).
   - `GET /catalog/elektronika?page=1&sort=relevance`
   - `GET /catalog/elektronika?page=1&sort=most-liked`
   - `GET /catalog/elektronika?page=1&page_size=120`
   - `GET /catalog/elektronika?page=99`
   - `GET /catalog/elektronika?page=1` — no `Authorization` header
2. **Search: a query, a facet that narrows it, and its two refusals** — a query answers `200` with `total 2000` and its
   count echoed; adding the `Stan = nowe` facet answers `200` with `total 1916` and `applied [{Stan, nowe}]`; the facet
   combination nobody sells (`Stan = używane`) is **refused** `404 NO_RESULTS` carrying `applied [{Stan, używane}]`
   rather than an empty list; a query with no text is refused `422 QUERY_REQUIRED` (DoD5, search steps 1–4; element 11
   RULE-2/RULE-3).
   - `GET /search?q=iPhone+charger&page=1&sort=relevance` → `200`
   - `GET /search?q=iPhone+charger&stan=nowe&page=1` → `200`
   - `GET /search?q=iPhone+charger&stan=używane&page=1` → `404 NO_RESULTS`
   - `GET /search?q=&page=1` → `422 QUERY_REQUIRED`
3. **An offer's quote, decided by the `confirm_at` probe** — with `confirm_at=2026-12-02T17:40` the offer answers
   `eta_date 2026-12-03`, `line_shown true`, `cutoff "kup do 18:00"`; without the probe the same service on a
   `2026-12-04` clock answers `2026-12-07` (DoD5, offer step 1; D26's probe, the one DoD9 reuses).
   - `GET /offers/17215270927?confirm_at=2026-12-02T17:40`
   - `GET /offers/17215270927`
4. **An offer nothing can be promised for** — the out-of-stock offer answers `200` with `availability outOfStock`,
   `eta_date null`, `line_shown false` and `reason OUT_OF_STOCK` (a reason, not a silence); an offer that does not exist
   is refused `404 OFFER_NOT_FOUND {offerId}`; the same route without a token is `401` (DoD5, offer steps 2–4; DoD6's
   out-of-stock case).
   - `GET /offers/OUT-0001`
   - `GET /offers/00000000000`
   - `GET /offers/17215270927` — no `Authorization` header
5. **The provider on its own** — `mock-provider` serves the out-of-stock offer `200` with `stock {units: 0}` (absorbed,
   not refused), answers an unconfigured country `404 NO_CONFIGURATION {country XX}`, and answers a query with no
   result `200 {total: 0}` (DoD6, the three steps its row names).
   - `GET 127.0.0.1:8090/offers/OUT-0001`
   - `GET 127.0.0.1:8090/delivery-time-configuration?country=XX`
   - `GET 127.0.0.1:8090/search?q=iPhone+charger&stan=odnowione`
6. **The prototype: four flows, nine stories, one gate** — the gallery's own flows walk `catalog → open offer`,
   `offer → back to catalog` and `catalog → search`, and then the gate run over the same build prints `9/9` stories
   `PASS`, `4/4` flows `PASS` and `QUALITY GATE PASSED`, exit `0` (DoD7).
   - story `catalog-view--default`, `#open-offer`, `#back-to-catalog`, `#open-search`, `#open-offer-1`
   - `node verify-storybook.frames.cjs http://localhost:6014 --flow flows.json`
7. **The live contract, and the goldens it rewrote** — `./prototypes/prove-local.sh` answers `5 + 4 + 4 + 8 = 21` of 21
   live steps green and exits `0` (DoD8), and the basket document it shares the probe with carries `13`
   `deliveryEstimate` goldens — `10` at `2026-12-03`, `1` `null` with `OUT_OF_STOCK`, `0` occurrences of the retired
   `today` range, `13` `confirm_at=2026-12-02T17:40` probes (DoD9).
   - `./prototypes/prove-local.sh` from `docs/specs/browsing-delivery`
   - `grep deliveryEstimates / eta_date / today / confirm_at` over `docs/specs/basket/prototypes/basket-api.prove.md`

**Row coverage.** DoD5 → chapters 1–4, which put all **13** of the three routes' live steps on screen with their
statuses (`401` included) — DoD5 as written also states a `prove explain` resolution of `5 / 4 / 4` steps, and that
command is not shown, the steps themselves are · DoD6 → 5 · DoD7 → 6 · DoD8 → 7 · DoD9 → 3 and 7.

## What the video does not cover

Each row below is proven in `prove-of-done.md` and is not a browser surface, so it is stated rather than recorded:

- **DoD1–DoD4** — the four case documents (`offer-content` 21, `result-set` 21, `quoted-eta` 15, `delivery-estimate` 20
  cases) hold no HTTP step; their proof is `prove validate` plus a JSON read of their own tables.
- **DoD5's `prove explain` half** — the `5 / 4 / 4` step resolution is a command over the documents; the video shows the
  same 13 steps executed against the live service instead.
- **DoD6 steps 1–4, 6–7** — the provider's priced offer, its `does-not-exist` `404 OFFER_NOT_FOUND`, its configured
  `country=PL` configuration and its catalog/search reads. The chapter shows the three steps the row names by hand: out
  of stock, unconfigured country, empty query.
- **DoD8's other two slices** — the basket and checkout runners (`24 passed` each) are separate clusters of steps in
  their own specs' demos; only the browsing runner is recorded here.
- **DoD9's git side** — that the range left in the same commit that rewrote the goldens (`2f542cf`) is a `git log -S`
  observation, not a screen.

## Re-record

```sh
cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce
.agents/skills/run-apps/scripts/run-apps status          # must print GREEN
.agents/skills/run-apps/scripts/run-apps auth            # the customer token lives one hour; a stale one answers 401
demo/browsing-delivery/scripts/servers.sh start          # 6014 gallery + 8099 viewer  → "storybook=200 viewer=200"
python3 demo/browsing-delivery/scripts/preflight.py      # 19 answers plus the gate and the runner; must exit 0
playwright-cli open http://127.0.0.1:8099/goldens && playwright-cli resize 1280 720
playwright-cli --raw run-code --filename=demo/browsing-delivery/record.js > demo/browsing-delivery/chapters.json
node ~/.agents/skills/demo/references/embed-chapters.mjs \
  demo/browsing-delivery/browsing-delivery.webm demo/browsing-delivery/chapters.json \
  demo/browsing-delivery/browsing-delivery.chapters.mkv
demo/browsing-delivery/scripts/servers.sh stop
```

The recording lands where the `playwright-cli` session's working directory is, so `open` it from the repository root
(the take must not be started from `/tmp`). `chapters.json` comes back as a JSON *string*; unwrap it before muxing —
it is versioned with the other artifacts, as `demo/checkout/chapters.json` already is, while the video, the
ffmetadata and `run/` stay out of git.

If a value differs from `prove-of-done.md`, stop and fix the tree — do not record a wrong claim.
