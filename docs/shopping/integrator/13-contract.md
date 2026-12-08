## 20 The contracts of record

The contracts are three commands, one per slice. Each runs its document against a running cluster, mints its
own tokens, states its own probe instant and prints the step that failed rather than a summary.

```sh
cd docs/specs/basket && ./prototypes/prove-local.sh
cd docs/specs/checkout && ./prototypes/prove-local.sh
cd docs/specs/browsing-delivery && ./prototypes/prove-local.sh
```

<!-- evidence: services/shopping/scripts/prove.sh:1-7, services/shopping/scripts/prove-checkout.sh:1-7, services/shopping/scripts/prove-browsing.sh:1-7 -->

### 20.1 Why this document cannot quote them

Two facts make the executable contracts invisible to the pipeline that renders these pages, and a reader who
expects per-operation transcripts should know them:

- The service's own end-to-end file is a **healthcheck**: three requests to the management surface, run by
  `hurl`, and nothing about an offer, a basket or a checkout. It is the scaffolded smoke test, not a contract.
- Each contract is a `prove` document: a markdown scenario whose steps are prose headings, an HTTP request
  block, a response block and a golden body. No extractor in this repository reads that format, so the
  operation chapters quote no request and no response, and the field tables in chapter 18 are read from the
  handler records instead.

That is a limit of this docset, not of the contracts. They are precise: the basket's and the checkout's
`prove explain` each report twenty-four steps, the browsing runner's four documents report twenty-one between
them, and `prove validate` reports nothing at all when every variable and every block is well-formed.

<!-- evidence: services/shopping/e2e/healthcheck.hurl:1-2, docs/specs/basket/prove-of-done.md:5-8, docs/specs/browsing-delivery/prove-of-done.md:1-8 -->

### 20.2 What each runner does for you

| Step | Why it exists |
|---|---|
| checks the cluster is green and finds the service's port | neither contract is a simulation: both talk to the deployed service |
| mints the realm tokens the documents need | no token is typed by hand, and the basket's `403` case needs the non-customer identity |
| hands each document **its own target** as `--var` | the browsing runner drives two: the service on `8082` and the provider on `8090`, and a document's own `base_url` would otherwise win |
| asserts that a `--var` still outranks the document's own `**vars:**` block | a `prove` release that flipped the tier order would silently send the contract to the wrong service |
| probes the routes before the run | a stale image or a misconfigured client is named instead of surfacing as the first or the last step |

<!-- evidence: docs/specs/basket/prototypes/prove-local.sh:1-31, docs/specs/browsing-delivery/prototypes/prove-local.sh:19-34, docs/specs/browsing-delivery/prototypes/prove-local.sh:1-17 -->

No runner derives a date, and that is the one change a reader of the older contract chapters should notice: the
confirmation instant is a **stated probe** in the document (`confirm_at=2026-12-02T17:40`), and the service
computes the day from the provider's configuration, so a run does not depend on the wall clock. The two date
variables the basket runner used to derive are gone: they existed to feed a configured range, and the range was
retired with the calculation.

<!-- evidence: docs/specs/basket/prototypes/prove-local.sh:29-31, docs/specs/browsing-delivery/prototypes/prove-local.sh:32-34, services/shopping/src/main/java/shop/shopping/browsing/EstimateProbe.java:14-20 -->

One difference between the runners is worth knowing before a run, because it makes the checkout contract
stateful in a way the other two are not: `ordered` writes the ordering customer's last used recipient, and the
next read answers it as a prefill. The checkout runner therefore deletes that row before it starts, keyed by
the token's subject, so step 6's `"recipient": null` golden stays reachable on a warm database. The golden is
not weakened by it — a first visit has nothing to prefill, and that is the fact the step asserts.

<!-- evidence: docs/specs/checkout/prototypes/prove-local.sh:257-273, docs/specs/checkout/log.md:91 -->

`--dry-run` performs the whole environment half and prints the command line with the tokens masked, so the
environment can be checked without running the contract. It is not side-effect free for the basket: the first
probe is step 1's own request, and that request creates the customer's basket. The browsing run is the
exception — every browsing route is a read, so its dry run sends nothing that writes.

<!-- evidence: docs/specs/basket/prototypes/prove-local.sh:15-16, docs/specs/browsing-delivery/prototypes/prove-local.sh:47-49 -->

### 20.3 What the basket contract covers

The twenty-four steps walk the whole interface once, in the order a client uses it: the list, the empty
basket, two adds, a repeated add, a quantity, its refusals, the currency mismatch, the unknown offer, three
selection commands, a refused handover, the row that goes out of stock, the deselect that unblocks it, the
handover itself, its repeat, the described removal, the blocked handover it causes, an unauthenticated call
and a service token on a customer route.

Two properties of that sequence are load-bearing and are easy to break by changing a route:

- The fixture's stock answers are a per-offer queue calibrated to the steps: the row that goes out of stock
  at step 15 does so because that step's pull is the tenth read of that offer. A route that starts or stops
  pulling moves the transition by a step and shows up as a golden mismatch.
- The repeated handover at step 19 compares against the revision the first one returned, so the handover's
  identity must be content-derived and must not move when nothing about the content moved.

<!-- evidence: services/shopping/docs/offer-fixture.md:62-80, docs/specs/basket/prove-of-done.md:118-119 -->

### 20.4 What the browsing contract covers

Four documents, three targets' worth of steps: the category listing answers a result set and refuses the page
past the end, the query surface echoes the facets it applied and refuses both an empty query and a combination
that matched nothing, the offer page answers content and sentence in one body and refuses only the offer nobody
sells, and the provider's own document pins the wire shapes all three read. Five, four, four and eight steps.

Two of those refusals are the browsing slice's own vocabulary and reach the wire only here:
`422 QUERY_REQUIRED` and `404 NO_RESULTS` with the applied facets. `404 OFFER_NOT_FOUND` is the basket's own
code, answered by both slices because the fact is the same one.

<!-- evidence: docs/specs/browsing-delivery/10-catalog-api.md:1-19, docs/specs/browsing-delivery/11-search-api.md:1-19, docs/specs/browsing-delivery/12-offer-api.md:1-21 -->

### 20.5 What the checkout contract covers

Its twenty-four steps are the whole confirm path and every refusal a deployed service can reach without a
fault switch: the basket routes it starts from, the open checkout, a refused confirmation, a stale revision, a
missing body field, an unknown method, a point without its id, the choice of a method, the invoicing refusal,
the recipient without a phone, the satisfied guard, the order itself, the replay, the page after the order, the
archived basket, the frozen write, the unauthenticated and the wrong-scope call, and a basket nobody handed
over.

Four refusals of that vocabulary are **not** in the run, and the reason is reachability rather than importance:
`DELIVERY_METHOD_NOT_FEASIBLE` needs a deployment whose policy excludes a method, `PRICE_CHANGED` needs a
price to move between two steps, the three payment refusals need a fake answering a fault, and the fulfilment
refusals need a fulfilment that refuses or is down. Each is proven one level below the wire — a table test, a
fault profile, or a scaled-down deployment — and the checkout's own acceptance record says which.

<!-- evidence: docs/specs/checkout/11-checkout-http-api.md:353-368, docs/specs/checkout/prove-of-done.md:5-8 -->

### 20.6 What no contract covers

Some rows of each specification's acceptance list have no wire surface and are proven inside the service
instead: applying the same observation twice, discarding an observation older than the row's read, and — on
the checkout — a definite fulfilment `4xx`, which no configuration of this deployment can produce. Both run
through the same code the routes use, so the behaviour is the deployed one even though no request can reach it.
Each specification's own evidence report states which halves of which rows are observed and which are
inferences, and this guide does not repeat a claim the report does not make.

The four provider faults are that same kind of absence: `unreadable`, `unavailable` and `priceChanged` are
readable only by restarting the service with the fault stated, because the switch is deployment configuration
and no route changes it. The browsing acceptance record names the four profiles and what each one produces.

<!-- evidence: docs/specs/basket/prove-of-done.md:58-59, docs/specs/checkout/prove-of-done.md:113-116, services/shopping/src/main/java/shop/shopping/browsing/ProviderFault.java:3-11 -->
