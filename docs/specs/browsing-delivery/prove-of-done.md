# Prove of done — browsing and delivery

Run: 2026-12-04, branch `feat/browsing-delivery`, HEAD `4f6628f`, working tree clean apart from this file.
Every row below is the corresponding row of [`spec.md`](spec.md) §Prove Definition of Done (`DoD1` … `DoD9`), executed in this
session against the local k3s of the `run-apps` skill — `v1.35.5+k3s1`, namespace `shopping`, `deployment/shopping`
`shopping:latest` 1/1 Ready, `deployment/mock-provider` `mock-provider:latest` 1/1 Ready, `run-apps status` = `green`, host
bridges `127.0.0.1:8082 → svc/shopping`, `127.0.0.1:8090 → svc/mock-provider`, `127.0.0.1:18081 → keycloak`. Every command is
printed as it was run, and every block that leaves `docs/specs/browsing-delivery` states its own directory as an absolute path, so
it is re-runnable from anywhere: `docs/specs/browsing-delivery` is the working directory of the `prove` rows (their scenario paths
are relative to it), and each runner resolves its own root.

| # | Row | Command | Observed | Result |
| --- | --- | --- | --- | --- |
| DoD1 | element 04's document validates and states 21 cases whose expected state/result/event match | `prove validate prototypes/offer-content.prove.md`; `prove cases prototypes/offer-content.prove.md \| wc -l`; `prove cases --format json prototypes/offer-content.prove.md` counting `expected.state` / `result` / `event` per case | `validate` exit `0`, stdout **0 bytes**; `21` case lines, grouped `identity` 5 · `variants` 5 · `price` 5 · `availability` 3 · `seller` 3; **21 of 21** cases carry `state`, `result` and `event` together — `state` = `priced` 5, `renderable` 3, `selected` 2, `incomplete` 2, `unrenderable` 2, `seller_stated` 2, `sellable` 1, `illegal` 1, `blocked` 1, `withdrawn` 1, `seller_unstated` 1 (Σ 21); `event` = `none` 19, `PricesChanged` 1, `ProductRemoved` 1; `result` = 14 distinct values over 21 cases | PASS |
| DoD2 | element 05's document validates, states 21 cases, and a zero-result combination answers `404` | `prove validate prototypes/result-set.prove.md`, `prove cases … \| wc -l`, and `prove cases --format json prototypes/result-set.prove.md` filtered on `expected.http_status == 404` | `validate` exit `0`, stdout **0 bytes**; `21` case lines (`paging` 5 · `facet` 4 · `ordering` 5 · `item fields` 4 · `variations` 3); exactly **one** case answers `404` — `result_count 0`, `state error_no_results`, `http_status 404` (the zero-count facet `Stan = odnowione`) | PASS |
| DoD3 | element 06's document validates, states 15 cases, and no case shows a line without a date | `prove validate prototypes/quoted-eta.prove.md`, `prove cases … \| wc -l`, and `prove cases --format json …` cross-checking each case's `eta.eta_date` against `expected.line_shown` | `validate` exit `0`, stdout **0 bytes**; `15` case lines (7 · 4 · 4); **9** cases carry a date and **6** do not, and **0** of the 6 undated cases show a line (`line_shown` false, `day` `null`) | PASS |
| DoD4 | element 07's document validates, states 20 cases, and every absent date carries one of the five reasons | `prove validate prototypes/delivery-estimate.prove.md`, `prove cases … \| wc -l`, and `prove cases --format json …` counting cases whose `expected.eta_date` is `null` | `validate` exit `0`, stdout **0 bytes**; `20` case lines (6 · 5 · 2 · 2 · 2 · 3); **6** cases answer `eta_date: null` and all **6** carry a reason from the closed five — `OUT_OF_STOCK` ×2, `UNAVAILABLE`, `CUSTOM_ORDER`, `NO_LEG_DATA`, `NO_CUTOFF_CONFIGURED`, 0 outside the vocabulary | PASS |
| DoD5 | the three route documents resolve **5 / 4 / 4** steps with the element files' statuses | `prove explain prototypes/{catalog,search,offer}-api.prove.md --config prototypes/prove.yaml --env local` | catalog **5** steps → `200, 404, 200, 200, 401`; search **4** → `200, 200, 404, 422`; offer **4** → `200, 200, 404, 401`; every step `target` on `http://127.0.0.1:8082` | PASS |
| DoD6 | the provider document resolves **8** steps, including the out-of-stock offer, the unconfigured country and the empty query | `prove explain prototypes/mock-provider.prove.md --config prototypes/prove.yaml --env local` | **8** steps, all on `http://127.0.0.1:8090`, statuses `200, 200, 404, 200, 404, 200, 200, 200`: step 2 `GET /offers/OUT-0001` → `200` (out of stock, absorbed rather than refused), step 5 `GET /delivery-time-configuration?country=XX` → `404` (unconfigured country; the live run read `{"code":"NO_CONFIGURATION"}`), step 8 `GET /search?q=iPhone+charger&stan=odnowione` → `200` (a query with no result — element 09's own word for it is "empty search", and its zero-answer is `{"total":0,…}` live) | PASS |
| DoD7 | the storybook gate prints `QUALITY GATE PASSED` over 9 stories and 4 flows | `npm run build-storybook`, then `python3 -m http.server 6014 --bind 127.0.0.1 --directory storybook-static` and `node verify-storybook.frames.cjs http://localhost:6014 --flow flows.json` | `checking 9 stories on http://localhost:6014`; **9/9** `PASS` (root 23 537 – 29 112 chars, 0 console errors); **4/4** flows `PASS` (`catalog -> open offer`, `catalog -> search`, `search -> open offer`, `offer -> back to catalog`); final line `QUALITY GATE PASSED`, exit `0` | PASS |
| DoD8 | `prove run` against a live service answers every step of DoD4–DoD6 green | `./prototypes/prove-local.sh` (browsing), then `docs/specs/basket` and `docs/specs/checkout` `./prototypes/prove-local.sh` | browsing runner exit `0`: catalog **5 passed**, search **4 passed**, offer **4 passed**, mock-provider **8 passed** = **21 of 21** live steps, no step `FAIL`; basket **24 passed** exit `0`; checkout **24 passed** exit `0` | PASS |
| DoD9 | the basket's 13 `deliveryEstimate` goldens are rewritten with the range replaced, and the basket route accepts the same `confirm_at` probe | `git log -S"today+2" -- docs/specs/basket/prototypes/basket-api.prove.md`; a scan of `basket-api.prove.md` for `deliveryEstimates`, `eta_date` and `today`; `docs/specs/basket/prototypes/prove-local.sh`; the offer route read with and without `confirm_at` (§DoD9 P1) | the range left in `2f542cf` (`feat(basket): the computed estimate, one per shipment`, 2026-12-03), the same commit that rewrote **13** `deliveryEstimates` blocks / **11** entries: **10** at `2026-12-03`, **1** `null` with `reason OUT_OF_STOCK`, **2** empty arrays, **0** occurrences of `today`; the basket document carries **13** `confirm_at=2026-12-02T17:40` probes and its runner passed 24/24, step 22 `PATCH /baskets/{id}/items?confirm_at=2026-12-02T17:40 … ok`; and the probe is what reaches that date — the same offer answers `2026-12-03` with it and `2026-12-07` without it on a `2026-12-04` clock | PASS |

## DoD1–DoD4 — the four case documents

The four documents carry **no HTTP step** at all (`grep -c "HTTP request"` = `0` in each), so `prove validate` plus `prove cases`
is the whole execution surface of these rows: the cases are calculations, and the expected tables are read as data through
`prove cases --format json`, never by eye. `prove validate` is silent on success — its `0`-byte stdout is the observation, and
the exit code is the verdict.

```
$ for f in offer-content result-set quoted-eta delivery-estimate; do printf '%s ' $f; prove cases prototypes/$f.prove.md | wc -l; done
offer-content 21
result-set 21
quoted-eta 15
delivery-estimate 20
```

The four sub-claims the rows add to those counts were computed from the same JSON, in one command each — DoD1's first (the
`state`/`result`/`event` its own wording names), then DoD2's `404`, DoD3's undated line and DoD4's five reasons:

```
$ prove cases --format json prototypes/offer-content.prove.md | python3 -c 'import json,sys,collections; c=[x["data"] for x in json.load(sys.stdin)["data"]]; print(len(c),"cases;",sum(1 for x in c if {"state","result","event"} <= set(x["expected"])),"carry state + result + event; events:",dict(collections.Counter(x["expected"]["event"] for x in c)),"; distinct results:",len({x["expected"]["result"] for x in c}))'
21 cases; 21 carry state + result + event; events: {'none': 19, 'PricesChanged': 1, 'ProductRemoved': 1} ; distinct results: 14
```

The `state` values the same JSON holds, counted the same way — DoD1's own vocabulary, not a restatement of the case titles: `priced` 5 ·
`renderable` 3 · `selected` 2 · `incomplete` 2 · `unrenderable` 2 · `seller_stated` 2 · `sellable` 1 · `illegal` 1 · `blocked` 1 ·
`withdrawn` 1 · `seller_unstated` 1 = 21.

```
$ prove cases --format json prototypes/result-set.prove.md | python3 -c 'import json,sys; c=[x["data"] for x in json.load(sys.stdin)["data"]]; print([(e["result_count"], e["state"], e["http_status"]) for e in (x["expected"] for x in c) if e.get("http_status") == 404])'
[(0, 'error_no_results', 404)]

$ prove cases --format json prototypes/quoted-eta.prove.md | python3 -c 'import json,sys; c=[x["data"] for x in json.load(sys.stdin)["data"]]; d=lambda x:(x["eta"] or {}).get("eta_date") is not None; print(len(c),"cases;",sum(map(d,c)),"with a date,",sum(not d(x) for x in c),"without;",sum(1 for x in c if not d(x) and x["expected"].get("line_shown")),"undated cases showing a line")'
15 cases; 9 with a date, 6 without; 0 undated cases showing a line

$ prove cases --format json prototypes/delivery-estimate.prove.md | python3 -c 'import json,sys; c=[x["data"] for x in json.load(sys.stdin)["data"]]; f={"OUT_OF_STOCK","UNAVAILABLE","CUSTOM_ORDER","NO_LEG_DATA","NO_CUTOFF_CONFIGURED"}; a=[x["expected"].get("reason") for x in c if "eta_date" in x["expected"] and x["expected"]["eta_date"] is None]; print(len(c),"cases;",len(a),"absent dates;",sum(r in f for r in a),"inside the five;",[r for r in a if r not in f])'
20 cases; 6 absent dates; 6 inside the five; []
```

## DoD5–DoD6 — the step resolutions, and then the steps themselves

`prove explain` resolves the steps without sending them, which is what the rows ask for; the same four documents then ran for
real under `DoD8`, and the observed statuses are the resolved ones — `404` for `page=99` (catalog step 2), `404` for the
zero-result search combination (search step 3), `422` for an empty query (search step 4), `404` for `offers/00000000000` (offer
step 3), `401` on both routes without an `Authorization` header (catalog step 5, offer step 4), `404` for `country=XX` and `200`
for `stan=odnowione` on the provider (steps 5 and 8).

```
$ cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/docs/specs/browsing-delivery && for f in catalog-api search-api offer-api mock-provider; do prove explain prototypes/$f.prove.md --config prototypes/prove.yaml --env local | grep -E '^    [0-9]+  http  |^      expect  '; done
```

## DoD7 — the storybook gate

`npm run build-storybook` rebuilt the gallery from source into `prototypes/.storybook/storybook-static` (`Preview built`,
9 entries in `index.json`); the gate then read that build over a plain static server on the port the row names, `6014`.

```
$ cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/docs/specs/browsing-delivery/prototypes/.storybook
$ npm run build-storybook
$ python3 -m http.server 6014 --bind 127.0.0.1 --directory storybook-static >/tmp/sb-6014.log 2>&1 &   # killed when the gate exits
$ node verify-storybook.frames.cjs http://localhost:6014 --flow flows.json >/tmp/dod7-gate-6014.log 2>&1; echo "exit=$?"; cat /tmp/dod7-gate-6014.log
exit=0
checking 9 stories on http://localhost:6014
  PASS catalog-view--default (root 29112 chars)
  PASS catalog-view--loading (root 23873 chars)
  PASS offer-detail-view--default (root 24698 chars)
  PASS offer-detail-view--out-of-stock (root 24992 chars)
  PASS offer-detail-view--unavailable (root 24869 chars)
  PASS offer-detail-view--eta-unknown (root 24742 chars)
  PASS search-view--default (root 27727 chars)
  PASS search-view--empty (root 23537 chars)
  PASS search-view--filtered (root 25492 chars)
flow catalog -> open offer
  PASS #open-offer -> http://localhost:6014/?path=/story/offer-detail-view--default&globals=viewport:responsive
flow catalog -> search
  PASS #open-search -> http://localhost:6014/?path=/story/search-view--default&globals=viewport:responsive
flow search -> open offer
  PASS #open-offer-1 -> http://localhost:6014/?path=/story/offer-detail-view--default&globals=viewport:responsive
flow offer -> back to catalog
  PASS #back-to-catalog -> http://localhost:6014/?path=/story/catalog-view--default&globals=viewport:responsive

QUALITY GATE PASSED
```

The transcript above is `/tmp/dod7-gate-6014.log`, written by that command on port `6014` — the port the row names — so the
quoted output is tied to this run and not to any earlier gate on another port.

## DoD8 — against the deployed stack

The spec's own parenthetical ("not yet possible: no mock listens on `8090` until implementation") is now false: a
`mock-provider` pod is Ready in `shopping` and its `8090` bridge is open, so the live run happened. DoD8 is the one row that
**cannot** be executed without the deployed stack — it needs a GREEN `run-apps` cluster (catalog, fulfillment and shopping all
counted), the `shopping` bridge on `8082` for the three route documents, and the provider both in-cluster (the service reads it)
and on `8090` (only `mock-provider.prove.md` does). This repository does carry the cluster itself — `.agents/skills/run-apps/`
bootstraps k3s, builds the images and applies the manifests — but the runner starts nothing: it refuses on a non-GREEN cluster
rather than deploying, and the one leg `run-apps` has no path for is the provider's (image, manifest, `8090` bridge, §Known gaps).

```
$ cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/docs/specs/browsing-delivery && ./prototypes/prove-local.sh > /tmp/dod8-browsing.log 2>&1; echo "exit=$?"; cat /tmp/dod8-browsing.log
exit=0
prove-local: prototypes/catalog-api.prove.md
[1/5] http request GET http://127.0.0.1:8082/catalog/elektronika?page=1&sort=relevance ... ok
[2/5] http request GET http://127.0.0.1:8082/catalog/elektronika?page=99 ... ok
[3/5] http request GET http://127.0.0.1:8082/catalog/elektronika?page=1&sort=most-liked ... ok
[4/5] http request GET http://127.0.0.1:8082/catalog/elektronika?page=1&page_size=120 ... ok
[5/5] http request GET http://127.0.0.1:8082/catalog/elektronika?page=1 ... ok
5 passed
prove-local: prototypes/search-api.prove.md
[1/4] http request GET http://127.0.0.1:8082/search?q=iPhone+charger&page=1&sort=relevance ... ok
[2/4] http request GET http://127.0.0.1:8082/search?q=iPhone+charger&stan=nowe&page=1 ... ok
[3/4] http request GET http://127.0.0.1:8082/search?q=iPhone+charger&stan=u%C5%BCywane&page=1 ... ok
[4/4] http request GET http://127.0.0.1:8082/search?q=&page=1 ... ok
4 passed
prove-local: prototypes/offer-api.prove.md
[1/4] http request GET http://127.0.0.1:8082/offers/17215270927?confirm_at=2026-12-02T17:40 ... ok
[2/4] http request GET http://127.0.0.1:8082/offers/OUT-0001 ... ok
[3/4] http request GET http://127.0.0.1:8082/offers/00000000000 ... ok
[4/4] http request GET http://127.0.0.1:8082/offers/17215270927 ... ok
4 passed
prove-local: prototypes/mock-provider.prove.md
[1/8] http request GET http://127.0.0.1:8090/offers/17215270927 ... ok
[2/8] http request GET http://127.0.0.1:8090/offers/OUT-0001 ... ok
[3/8] http request GET http://127.0.0.1:8090/offers/does-not-exist ... ok
[4/8] http request GET http://127.0.0.1:8090/delivery-time-configuration?country=PL ... ok
[5/8] http request GET http://127.0.0.1:8090/delivery-time-configuration?country=XX ... ok
[6/8] http request GET http://127.0.0.1:8090/catalog/elektronika?page=1&sort=relevance ... ok
[7/8] http request GET http://127.0.0.1:8090/search?q=iPhone+charger&stan=nowe ... ok
[8/8] http request GET http://127.0.0.1:8090/search?q=iPhone+charger&stan=odnowione ... ok
8 passed
```

Both transcripts above and below are the log files those commands write (`/tmp/dod8-browsing.log`, `/tmp/basket-run.log`,
`/tmp/checkout-run.log`), printed with `cat`/`tail` on the same line that produced them.

`DoD4`'s document contributes no live step of its own (a case document has no request, §DoD1–DoD4); the calculation it states
reaches the wire through offer-api steps 1–2 and the basket's 13 `deliveryEstimate` goldens that `DoD9` runs. The 21 live steps
above are therefore the whole of what `prove run` can answer for `DoD4`–`DoD6`.

The same cluster, the same run, one command per other slice — run so that the shopping image serving the browser routes is also
proved against its two neighbours:

```
$ cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/docs/specs/basket && ./prototypes/prove-local.sh > /tmp/basket-run.log 2>&1; echo "exit=$?"; tail -1 /tmp/basket-run.log
exit=0
24 passed
$ cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/docs/specs/checkout && ./prototypes/prove-local.sh > /tmp/checkout-run.log 2>&1; echo "exit=$?"; tail -1 /tmp/checkout-run.log
exit=0
24 passed
```

## DoD9 — the basket's rewritten goldens and the shared probe

The row has three parts and each was observed on the tree, not inferred from prose. The golden count is **13**
`deliveryEstimates` blocks — the number element 13 names — of which 11 carry an entry and 2 are empty arrays; the string
`today` does not occur in the document at all, so the range the row replaces is gone rather than shadowed.

```
$ cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/docs/specs/basket/prototypes && python3 - <<'EOF'
import re
text = open('basket-api.prove.md').read()
blocks = re.findall(r'"deliveryEstimates":\s*\[', text)
print("blocks:", len(blocks), "eta_date values:", re.findall(r'"eta_date":\s*("?[^,\n]+)', text), "today:", text.count("today"))
EOF
blocks: 13 eta_date values: ['"2026-12-03"', '"2026-12-03"', '"2026-12-03"', '"2026-12-03"', '"2026-12-03"', '"2026-12-03"', '"2026-12-03"', 'null', '"2026-12-03"', '"2026-12-03"', '"2026-12-03"'] today: 0
```

```
$ cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce && git log -S"today+2" --oneline -- docs/specs/basket/prototypes/basket-api.prove.md
2f542cf feat(basket): the computed estimate, one per shipment
4af3149 feat(prove): one command runs the basket contract against the cluster
```

`2f542cf` is both the commit that stops writing the range and the commit that rewrites `basket-api.prove.md` (its `prove-local.sh`,
`prove.yaml` and the checkout counterparts with it — 63 files, no browsing runner existed yet) — the "same change" the row
demands. The single `null` date is not a hole in the goldens: it is
the `OUT_OF_STOCK` case, whose `reason` and `blocked_items` carry the answer, exactly as element 07 requires.

The shared probe is proved by the run, not by the document: `confirm_at` appears on 13 requests of the basket contract, and all
13 steps passed, including the item patch the row's `D26` names.

```
$ cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce/docs/specs/basket/prototypes && grep -c "confirm_at=2026-12-02T17:40" basket-api.prove.md
13
```

Three links make that decisive rather than incidental, and each is an observation.

**P1 — the golden's date is unreachable without the probe.** On the same deployed service, on a machine whose clock reads
`2026-12-04`, the same offer answers two different days: `2026-12-03` when the caller states the instant, `2026-12-07` when it does
not. A basket golden reading `2026-12-03` can therefore only have been computed from `confirm_at=2026-12-02T17:40` — which is why
the 13 steps that carry the probe are the evidence, and a golden alone would not be.

```
$ cd /Users/michal/workspace/bottega-ai-mind/eval/ecommerce
$ TOK=$(grep -m1 '^export SHOPPING_CUSTOMER_TOKEN=' .agents/runtime/tokens.env | sed "s/^export SHOPPING_CUSTOMER_TOKEN=//; s/'//g") && TOK="$TOK" python3 -c "
import json, os, urllib.request
tok = os.environ['TOK']
def get(url):
    request = urllib.request.Request(url, headers={'Authorization': 'Bearer ' + tok})
    with urllib.request.urlopen(request, timeout=30) as response:
        return json.load(response)
for probe in ('?confirm_at=2026-12-02T17:40', ''):
    print(probe or '(no probe)', '->', json.dumps(get('http://127.0.0.1:8082/offers/17215270927' + probe)['eta'], ensure_ascii=False))
"
?confirm_at=2026-12-02T17:40 -> {"eta_date": "2026-12-03", "line_shown": true, "cutoff": "kup do 18:00", "cost": {"amount": "0,00", "currency": "PLN"}, "free_when": "SMART"}
(no probe) -> {"eta_date": "2026-12-07", "line_shown": true, "cutoff": "kup do 18:00", "cost": {"amount": "0,00", "currency": "PLN"}, "free_when": "SMART"}
```

**P2 — the basket routes read the same probe rule through their own type, not through a copy of the rule.** `confirm_at` is a
request parameter on `BasketController.java:37`, `BasketItemsController.java:48` and `:56`, and `BasketSelectionController.java:43`;
the type those routes hand it to is the constructor dependency `ConfirmAt` of `ShipmentEstimates.java:57`, and the offer route's
decision is `EstimateProbe.java`. Those are **two** types, deliberately: a slice is closed against its neighbours (D5, D6), so a
shared probe would have to live in a shared model package and `delivery/` owns no such type. What makes them one rule is the key
and its meaning, not a shared class — both read `browsing.estimate.confirm-at-probe`, both read the stated text as a wall-clock
time in the configuration's zone, and both leave a text no calendar time reads to the service's one advice (element 12 RULE-4).

**P3 — the deployment honours it.** `.agents/skills/run-apps/manifests/shopping/kustomization.yaml:33` sets
`BROWSING_ESTIMATE_PROBE=true`, while the shipped default is `false`
(`services/shopping/src/main/resources/application.yml:109`). That is exactly what P1 needs: the probe is live in this cluster and
would be ignored in a deployment that did not state it.

The run that carried them is the basket runner of §DoD8 (its own command: `cd docs/specs/basket && ./prototypes/prove-local.sh`,
one process, 24 steps, `24 passed`, exit `0`). Two of its lines, verbatim:

```
[22/24] http request PATCH http://127.0.0.1:8082/baskets/B-4a599c67/items?confirm_at=2026-12-02T17:40 ... ok
24 passed
```

## Summary

- proven: **9/9** · failed: 0 · not executed: 0
- `DoD8` is the only row that needs the running stack; every other row is a command over the repository plus, for `DoD7`, a
  static server. A machine with no cluster can therefore execute 8 of 9 rows.
- The four case documents are the reason `DoD1`–`DoD4` are cheap: they state calculations, so their proof is `validate` plus a
  JSON read of their own tables — and `DoD8` proves the one path by which those calculations reach a customer.
- **What this audit did not change:** nothing in this document edited the spec, a golden, or a service. Each row ran against the
  tree as `4f6628f` left it.
- **Corrections made after an independent review of this document:** DoD1's third clause is now observed rather than implied
  (`state`/`result`/`event` counted per case instead of "carries an expected object"); DoD8's basket and checkout commands name the
  log files the runs actually wrote; §DoD8 no longer claims that nothing in this repository starts the stack (`.agents/skills/run-apps/`
  does, and only the provider leg is manual); DoD7's transcript was re-taken on `6014` into `/tmp/dod7-gate-6014.log`, so the quoted
  output is tied to the port the row names; DoD6 states all eight statuses; and DoD9's probe claim now carries its three links
  (P1–P3) instead of resting on the step count alone.

## Known gaps this document does not claim

- **The five documentation defects the branch review found in `docs/shopping/**`.** They were enumerated against the tree as this
  document left it; the `documentation` node regenerated that docset in parallel, and each one is now checked against the current
  tree. All five are **closed by that pass**:
  - `system/02-architecture.md:3,21,57` — now "three slices" (`:3`), and §2.1 (`:11-41`) is the browsing chapter: the three read
    routes, `ResultSetView`/`OfferView`, the three adapters plus `ProviderHttpClient`, `EstimateProbe` and `BrowsingConfiguration`;
    `OfferSnapshotRead` appears nowhere in `docs/shopping/**` and `ShipmentEstimates` is described as the grouping (`:53`), not as one
    "latest `to`";
  - `business/03-business-rules.md:101-110` — §3.8 now states one computed date per seller shipment, the `confirm_at` probe, the
    five named reasons and "no basket-level date, no latest day and no window" (`:103-112`);
  - `runbook/03-configuration.md:20-22,37` — the rows name `browsing.provider.base-url`, `.fault`, `.connect-timeout`/`.read-timeout`
    and `browsing.estimate.confirm-at-probe`, each with its own failure;
  - `integrator/13-contract.md:42` — that line is now an evidence comment; the chapter states **three** contracts, one per slice
    (`:3-9`), and the retired range survives only as the note that records its retirement (`:44-47`);
  - `diagrams/slices.mmd` — regenerated: the browsing slice and its three read routes are drawn beside the other two.
- **Two stale slice counts survive that pass**, found while checking the five above and not on the review's list.
  `runbook/01-purpose.md:5` still says the manual is written "for both slices, basket and checkout", and
  `system/03-context.md:47-48` still names "every basket and checkout route" for the customer scope, while
  `AppConfiguration.java:78-80` gives that same scope the three browsing routes. Both are one-line corrections for whoever owns the
  regenerated docset.
- **The spec's own DoD8 parenthetical is corrected here, not there.** `spec.md:309` still reads "not yet possible: no mock listens
  on `8090` until implementation"; the implementation landed and the row passes. The spec is a closed session's artefact, so the
  correction lives in this record and the sentence stays for whoever reopens it.
- **The provider pod is a manual step.** `run-apps` builds only Gradle/Jib images and opens no host port for `mock-provider`, so a
  cold machine has to build, import, apply and forward `8090` by hand — `prototypes/prove-local.sh` prints those exact commands
  instead of running them, and no row here can close that gap.
- **The gate runs against a static build, not the dev server.** `DoD7` names `localhost:6014`; this run served
  `storybook-static` on that port, which is the same artefact the plan's own gate line builds (`plan.md:30`) and is deterministic,
  where the dev server is not.
- No latency, volume or SLO row is claimed: the spec states none, and this document invents none.
