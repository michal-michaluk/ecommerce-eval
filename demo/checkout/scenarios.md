# Acceptance scenarios — checkout

Six user-visible scenarios of the checkout slice, one per chapter of
[`checkout.chapters.mkv`](checkout.chapters.mkv). Each is a step of
[`docs/specs/checkout/prototypes/checkout-api.prove.md`](../../docs/specs/checkout/prototypes/checkout-api.prove.md),
recorded against the live cluster on `127.0.0.1:8082`; the expected values are the ones
[`docs/specs/checkout/prove-of-done.md`](../../docs/specs/checkout/prove-of-done.md) observed on the same contract.
Every answer is read with its status, so the `200`/`201`/`422`/`400` named below is the response's own.

1. **Read the open checkout** — one `GET` answers `state: open`, `revision 3`, `order: null`, `paidTotal: null`,
   `repricedTotals` `164880 / 0 / 9990 / 174870` and a guard that is not ready (`DELIVERY_NOT_CHOSEN`,
   `RECIPIENT_MISSING`, `missing ["recipient"]`); the same read shows both lines re-priced at `99890` / `64990` and
   the two options — `ALLEGRO_ONE_BOX {price 0, listPrice 10490}`, `COURIER {price 14990, listPrice null}` (DoD6, DoD38).
   - `GET /checkouts/{basketId}` — state, revision, order, totals, guard
   - `GET /checkouts/{basketId}` — the lines and the options with their prices
2. **Choose the one-box delivery** — `200`: `delivery {ALLEGRO_ONE_BOX, price 0, PICKUP_POINT POINT-WRO-001}`,
   `totalWithDelivery 164880`, `difference {productValue same 0, delivery cheaper 9990, totalWithDelivery cheaper 9990}`,
   the options re-read in the same answer, and `DELIVERY_NOT_CHOSEN` gone from the guard (DoD7, DoD38).
   - `PATCH /checkouts/{basketId}/delivery {"methodCode":"ALLEGRO_ONE_BOX","location":{"kind":"PICKUP_POINT","pointId":"POINT-WRO-001"}}`
3. **Save the recipient — the guard turns ready** — an invoice without a NIP is refused `422 INVOICING_DATA_INCOMPLETE`
   with `reasons ["INVOICING_NIP_MISSING"]` beside `missing ["invoice.nip"]` (DoD18, DoD39); a recipient without a phone
   is refused `400` on `phone` (DoD19); the complete save answers `200` with the stored recipient, the stored
   `delivery.methodCode "ALLEGRO_ONE_BOX"` and `guard {ready: true, reasons: [], missing: []}` (DoD8).
   - `PATCH /checkouts/{basketId}/recipient` — invoicing without a NIP
   - `PATCH /checkouts/{basketId}/recipient` — no phone
   - `PATCH /checkouts/{basketId}/recipient` — phone and NIP together
4. **Confirm the order** — `201`, `state: ordered`, one order reference `OP-2026-…` at `fulfilment.state pending`,
   `duplicate: false`, and the `orderHash` the order was composed with (DoD9).
   - `POST /checkouts/{basketId}/confirmation {"revision": <the revision the page was rendered from>}`
5. **Confirm again — never a second order** — the repeat answers `200` with `duplicate: true`, the same `orderHash`,
   the same `placedAt` and the same `processingId`, and fulfilment's own store holds one row per hash (DoD10).
   - `POST /checkouts/{basketId}/confirmation` — the same body
   - `order-rows.sh` — `count(*)`, `count(distinct order_hash)` and the worst hash's row count on `fulfillment.order_processing`
6. **The receipt, and the basket it archived** — the same page now answers `200`, `state: ordered`,
   `paidTotal 164880`, the stored delivery and order, the options still listed read-only and `guard {ready: true}`;
   the basket the checkout consumed answers `200` with `state: "archived"` (DoD11, DoD12).
   - `GET /checkouts/{basketId}`
   - `GET /baskets/{basketId}`

## What the video does not cover

The recording is nine of the contract's twenty-four steps: **6 and 12–19**. Left out, with where each is proven:

- **Steps 7–11, 20 and 21** — the other refusals of the same routes: `422 CHECKOUT_NOT_READY` on an unfinished
  checkout (DoD13), `409 HANDOVER_STALE` after a newer handover (DoD14), `400` on a confirm without a revision (DoD15),
  `422 DELIVERY_METHOD_UNKNOWN` (DoD16), `422 DELIVERY_LOCATION_MISSING` (DoD17), `422 CHECKOUT_NOT_OPEN` on a delivery
  change after the order and the view that did not move (DoD11's read-only half). Each is a step of the contract and is
  observed in `prove-of-done.md`.
- **Steps 22–24** — the bare-status refusals: `401` without a token, `403` with a service token, `404` for a basket
  nobody handed over (DoD20, DoD21).
- **`DoD22a/b/c`** (payment unavailable, declined, amount mismatch), **`DoD23`** (a frozen checkout), **`DoD40`/`DoD41`**
  (fulfilment refusing or not answering) need the fault profiles of `services/shopping/k8s/overlays/k3d/faults/` —
  a rollout, not a request.
- **`DoD29`–`DoD34`** (a restart, the next-visit prefill, the offer/catalogue/CRM/parallel-confirm profiles) are
  observed in `prove-of-done.md` and pinned by tests; each needs the cluster re-shaped between requests.

Why six: the `demo` skill caps a demo at 3–6 scenarios (`~/.agents/skills/demo/SKILL.md`, Phase 1), and these six are
the page's own path — open, choose, save, order, replay, receipt — of which every other row is a fault or a refusal.

## Re-record

```bash
demo/checkout/scripts/record.sh     # prepare, record, mux, measure + embed chapters, one frame per chapter
```

`scripts/prepare.sh` opens the checkout the recording reads (basket, handover, revision; every request's status
checked) and clears the customer's `last_recipient` row, so every take starts from the same unnarrated page; the token
is minted by the `run-apps` skill, never typed. The chapter boundaries are measured off the recording's own outline
highlight, and the frames `run/check/` are what a take is checked against. The video is not versioned
(`.gitignore`), so it lives on the machine that recorded it and in the ticket's comment; `scenarios.md`,
`terminal-demo.yaml`, `chapters.json` and `scripts/` are.
