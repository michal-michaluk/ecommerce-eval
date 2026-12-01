## 17 The contracts of record

The contracts are two commands, one per slice. Each runs twenty-four steps against a running cluster, mints
its own tokens, derives its own dates, and prints the step that failed rather than a summary.

```sh
cd docs/specs/basket
./prototypes/prove-local.sh
```

```sh
cd docs/specs/checkout
./prototypes/prove-local.sh
```

<!-- evidence: docs/specs/basket/prototypes/basket-api.prove.md:11-15, docs/specs/checkout/prototypes/prove-local.sh:1-13, services/shopping/scripts/prove.sh:1-7 -->

### 17.1 Why this document cannot quote them

Two facts make the executable contracts invisible to the pipeline that renders these pages, and a reader who
expects per-operation transcripts should know them:

- The service's own end-to-end file is a **healthcheck**: three requests to the management surface, run by
  `hurl`, and nothing about a basket or a checkout. It is the scaffolded smoke test, not a contract.
- Each contract is a `prove` document: a markdown scenario whose steps are prose headings, an HTTP request
  block, a response block and a golden body. No extractor in this repository reads that format, so the
  operation chapters quote no request and no response, and the field tables in chapter 15 are read from the
  handler records instead.

That is a limit of this docset, not of the contracts. They are precise: `prove explain` reports twenty-four
steps for each, and `prove validate` reports nothing at all when every variable and every block is
well-formed.

<!-- evidence: services/shopping/e2e/healthcheck.hurl:1-2, docs/specs/basket/prove-of-done.md:5-8, docs/specs/checkout/prove-of-done.md:1-8 -->

### 17.2 What each runner does for you

| Step | Why it exists |
|---|---|
| checks the cluster is green and finds the service's port | neither contract is a simulation: both talk to the deployed service |
| mints both realm tokens | no token is typed by hand, and the `403` case needs the non-customer identity |
| derives `est_from`/`est_to` as today+2 and today+4 in `Europe/Warsaw` | the estimate is a date range, so a golden cannot pin it |
| asserts that a `--var` still outranks the document's own `**vars:**` block | a `prove` release that flipped the tier order would silently send the contract to the wrong service |
| probes the routes before the run | a stale image or a misconfigured client is named instead of surfacing as the first or the last step |

<!-- evidence: docs/specs/basket/prototypes/prove-local.sh:1-26, docs/specs/checkout/prototypes/prove-local.sh:7-38, services/shopping/AGENTS.md:15-17 -->

One difference between the two runners is worth knowing before a run, because it makes the checkout contract
stateful in a way the basket's is not: `ordered` writes the ordering customer's last used recipient, and the
next read answers it as a prefill. The checkout runner therefore deletes that row before it starts, keyed by
the token's subject, so step 6's `"recipient": null` golden stays reachable on a warm database. The golden is
not weakened by it — a first visit has nothing to prefill, and that is the fact the step asserts.

<!-- evidence: docs/specs/checkout/prototypes/prove-local.sh:18-24, docs/specs/checkout/log.md:91 -->

`--dry-run` performs the whole environment half and prints the command line with the tokens masked, so the
environment can be checked without running the contract. It is not side-effect free: the first probe is
step 1's own request, and for the basket that request creates the customer's basket.

<!-- evidence: docs/specs/basket/prototypes/prove-local.sh:18-20, docs/specs/checkout/prototypes/prove-local.sh:14-16 -->

### 17.3 What the basket contract covers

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

### 17.4 What the checkout contract covers

Its twenty-four steps are the whole confirm path and every refusal a deployed service can reach without a
fault switch: the basket routes it starts from, the open checkout, a refused confirmation, a stale revision,
a missing body field, an unknown method, a point without its id, the choice of a method, the invoicing
refusal, the recipient without a phone, the satisfied guard, the order itself, the replay, the page after the
order, the archived basket, the frozen write, the unauthenticated and the wrong-scope call, and a basket
nobody handed over.

Four refusals of that vocabulary are **not** in the run, and the reason is reachability rather than
importance: `DELIVERY_METHOD_NOT_FEASIBLE` needs a deployment whose policy excludes a method, `PRICE_CHANGED`
needs a price to move between two steps, the three payment refusals need a fake answering a fault, and the
fulfilment refusals need a fulfilment that refuses or is down. Each is proven one level below the wire — a
table test, a fault profile, or a scaled-down deployment — and the checkout's own acceptance record says
which.

<!-- evidence: docs/specs/checkout/11-checkout-http-api.md:353-368, docs/specs/checkout/prove-of-done.md:5-8 -->

### 17.5 What neither contract covers

Some rows of each specification's acceptance list have no wire surface and are proven inside the service
instead: applying the same observation twice, discarding an observation older than the row's read, and — on
the checkout — a definite fulfilment `4xx`, which no configuration of this deployment can produce. Both run
through the same code the routes use, so the behaviour is the deployed one even though no request can reach
it. Each specification's own evidence report states which halves of which rows are observed and which are
inferences, and this guide does not repeat a claim the report does not make.

<!-- evidence: docs/specs/basket/prove-of-done.md:58-59, docs/specs/checkout/prove-of-done.md:113-116 -->
