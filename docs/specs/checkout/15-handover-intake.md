# 15 — Handover intake grows into the stateful receiver

**Type:** `Simple changes` (`references/simple-changes.md`). The class exists (`services/shopping/src/main/java/shop/shopping/checkout/CheckoutService.java`), the payload exists
(`services/shopping/src/main/java/shop/shopping/kernel/Handover.java`), the receipt exists (`services/shopping/src/main/java/shop/shopping/kernel/CheckoutHandover.java`) and the slice is wired (`AppConfiguration.java:29-88`,
`application.yml:10-19`). What is missing is a place to keep what was accepted: today the slice holds one `Map` per process
(`CheckoutService.java:49`) and forgets every receipt on a restart, which element 03's `open → confirmed → ordered` lifecycle
cannot be built on (`checkout/package-info.java:5-8` says so in as many words).

**No new business concept, no new calculation, no new checkout wire surface.** The HTTP routes are element 11's; the four
decisions that read the stored state are elements 08, 09, 10 and 07's. This element turns "one accepted handover in memory" into
"one `CheckoutProcess` row", plus the one cross-slice port D23 needs — and it is where the refused handover becomes an answer at
all: the basket's own route refuses a frozen checkout with `422 CHECKOUT_FROZEN` instead of an unmapped `500` (change list).

## Change list

| Place | What changes | Observable outcome |
|---|---|---|
| `checkout/CheckoutService.java:73-101` `accept` | after the staleness check and the digest replay, load the row by `basketId` and, when there is none, create the `CheckoutProcess` in state `open` with the handover it accepted; when the row it holds is `confirmed` or `ordered`, refuse the handover with `CHECKOUT_FROZEN` (element 03 RULE-13); the `ConcurrentHashMap` goes | a handover opens **exactly one** checkout: a repeat returns the same receipt and still one row, while a frozen checkout answers the typed refusal and changes nothing |
| `checkout/CheckoutService.java:99-101` `stored` | writes the aggregate through the repository instead of a map, in the same transaction as the receipt it answers | a restart replaying the same digest answers the same `CO-<8hex>` — the receipt survives the process |
| `checkout/CheckoutService.java:120-124` stale-revision branch | unchanged in behaviour: a revision **older** than the one held is still refused as `HANDOVER_STALE` | an older revision is refused **and changes nothing**: same state, same digest, same receipt, same `updatedAt` |
| `checkout/CheckoutService.java:147-149` `mintedCheckoutId` | unchanged | `CO-<8hex>` keeps its spelling and its one mint per accepted handover |
| `checkout/CheckoutService.java:60-71` **new collaborators** | the receiver gains two: `DeliveryMethods` (element 04's catalogue) and `DeliveryMethodsPolicy` (element 09's decision) | the intake can answer RULE-7's question itself instead of guessing, and nothing else about the four answers changes |
| `checkout/CheckoutService.java:83-95,137-144` **new** re-validation | a newer handover is re-priced with element 09's verdict for the newer content and the **held** choice (`MethodRequest.of`, one factory shared with element 11's routes): feasible keeps the choice, and any other answer — `CONTENT_NOT_ELIGIBLE`, `LOCATION_REQUIRED`, or `METHOD_UNKNOWN` when the catalogue no longer offers the method — clears `delivery` through `CheckoutProcessEditor.reprice` while the recipient stays (element 03 RULE-7, D24) | a second handover can never leave a delivery the new content rules out; the guard at the confirm only judges what survived |
| `checkout/` **new** `CheckoutProcess` (aggregate), `CheckoutProcessRepository`, `DocumentCheckoutProcessRepository` | the state the slice needs for elements 07-11: `basketId` (key), `customerId`, `checkoutId`, `state`, `revision`, `contentDigest`, the accepted `Handover` as a JSONB document, and — written by element 11's confirm — the chosen `delivery`, the `recipient`, the amount the confirmation confirmed as `paidTotal` (element 11 §1 answers it from `confirmed` on, so it is stored and never recomputed: the confirmation is the only thing that ever knew it, element 07), the composed order's canonical `body` together with its `orderHash` and `placedAt`, and, once fulfilment answers, `processingId` **and fulfilment's own `state`** (`pending` on `201`, both needed by the `200` replay body) | one row per `basketId`, `@Version` guarding every write; the frozen order is what the `confirmed` retry re-sends byte-identical, and `orderHash`/`placedAt`/`paidTotal`/`processingId`/fulfilment `state` are what the `ordered` receipt and the `200 duplicate` body are read from, never re-fetched (element 03 RULE-13, element 12 §Idempotency, element 02 VIEW-24, element 11 §1/§4) |
| `checkout/` **new** `LastRecipientStore` (port + document store) | the recipient kept for the **next** visit, keyed by `customerId` — element 05 RULE-1's second key: written in the same transaction as the **`ordered`** transition (`open → confirmed → ordered`, element 03 RULE-13, **D42**), read by the next checkout's prefill | D14's "reused on the next visit" exists as data of this slice, not as a CRM pointer, so a second basket prefills without a CRM read and an archived basket costs the customer nothing; a checkout that never reached `ordered` costs the memory nothing either, because only that transition writes the row (D42) |
| `services/shopping/src/main/resources/db/changelog/` | two changesets: table `checkout_process` — primary key `basket_id`, unique `checkout_id`, columns `state` (the checkout's own `open`/`confirmed`/`ordered`), `revision`, `content_digest`, `handover jsonb`, `delivery jsonb`, `recipient jsonb`, `order_body jsonb`, `order_hash`, `placed_at`, `paid_total`, `processing_id`, `fulfilment_state`, `version`, timestamps — and table `last_recipient` — primary key `customer_id`, `recipient jsonb`, `updated_at` | the row exists after a restart, the freeze has columns to land in and the retry has the body it re-sends; `paid_total` sits beside `order_hash` because the confirmed amount has no other source once the confirmation has answered (element 11 §1); `fulfilment_state` is a second column because fulfilment's `pending` is not the checkout's `ordered`, and the `200` replay body carries it without a second call (element 11 §4); a second visit reads its recipient without a CRM answer; the schema is versioned with the basket's own changesets |
| `checkout/` **new** release path (D38) | a definite fulfilment `4xx` (`422 ORDER_INCOMPLETE`, `409 ORDER_HASH_CONFLICT`) returns the row to `open` and clears what the freeze wrote — `order_body`, `order_hash`, `placed_at`, `paid_total` → `null` — in the transaction that records the refusal; a `5xx` or a timeout writes nothing and leaves the row `confirmed` | after a definite refusal the customer edits and re-confirms; after an unknown outcome only an identical retry is allowed |
| `services/shopping/src/main/java/shop/shopping/kernel/ShoppingException.java` | `HANDOVER_STALE` stays (`:56`) and gains `CHECKOUT_FROZEN` beside it (`Error` template "basket %s was handed over while checkout %s is %s"), raised when a handover reaches a checkout in `confirmed` or `ordered` (element 03 RULE-13); the twelve wire codes element 11 answers with are added in that element (§Error advice), not by this change — `CHECKOUT_FROZEN` is the thirteenth new constant and carries no status of its own | the intake path refuses with `HANDOVER_STALE` or `CHECKOUT_FROZEN` and nothing else — a re-validation clears a field instead of refusing, so it adds no code — and both constants travel the in-process port only (D29) |
| `services/shopping/src/main/java/shop/shopping/BasketErrorAdvice.java:74-81` | `CHECKOUT_FROZEN` joins the `422` branch beside `BASKET_INACTIVE` (`:76-77`), in the service's one advice class (`shop.shopping` root, not a slice); element 11's own rows land in the same switch, so this is the one line here and not the only change the class sees. D29's "no HTTP code of its own" keeps its meaning — checkout invents no status, because no checkout route carries a handover — and the status the refusal reaches the wire with is the basket's own: the reading the operator settled for this increment, and the reason `basket/09-checkout-handover.md:55` ("`500`, logged … unreachable") and `basket/07-basket-http-api.md`'s `422` list are corrected with this change | a handover for a frozen checkout is refused with **`422 CHECKOUT_FROZEN`** on `PATCH /baskets/{basketId}/checkout` — body `{ "error": "CHECKOUT_FROZEN" }`, the same envelope as `422 BASKET_INACTIVE` — instead of the unmapped `500` the constant would otherwise get; the case is reachable from the day this element lands, not hypothetical (T7) |
| `kernel/` **new** `BasketArchive` port | `archive(ArchivedBasket)` with `ArchivedBasket(basketId, checkoutId, orderedAt)` — the type D23's crossing needs, in the shared `kernel` the way `CheckoutHandovers` already sits there (`kernel/CheckoutHandovers.java:20`); **implemented by the basket slice**, which reads `checkoutId` and `orderedAt` and archives its own basket | step 7 of element 11 §4 archives without this slice naming a basket type: the only cross-slice change in this increment, and `structure.slice-isolation` stays green (`ArchitectureTest.java:112-120`) |
| `checkout/package-info.java:1-12` | the "today that is the handover itself" paragraph is no longer true | the slice's own doc names the four elements it now implements |
| `ArchitectureTest.java:39,70-91,112-120` | **nothing**: the new types are package-private inside `shop.shopping.checkout` and reach `kernel` only | `structure.slice-package-private` and `structure.slice-isolation` stay green |

**What stays exactly as it is** — these are the invariants the change must not touch:

- the stale-`revision` refusal, with `HANDOVER_STALE` and the two revisions in the message (D35);
- the frozen refusal, with `CHECKOUT_FROZEN` and the two states in the message: `confirmed` and `ordered` accept no handover at all,
  because the order is composed and the content it was composed from may not move under it (element 03 RULE-13, D25);
- the digest replay: same `contentDigest` at any revision ≥ the held one answers the **same** receipt and writes nothing (D41);
- a handover at the held revision with a **different** digest is accepted, not swallowed — the payload changed after the previous
  one failed to store, and answering the old receipt would lose the customer's edit (`CheckoutService.java:88-91`);
- `CO-<8hex>` minting, one per accepted handover, and `checkoutId` never published by the basket (D41,
  `services/shopping/src/main/java/shop/shopping/kernel/CheckoutHandover.java:16-20`);
- the basket is never cleared here (basket HAND-6, D19): archiving is step 7 of element 11 §4, through `kernel`'s `BasketArchive`
  port implemented by the basket slice (D23, the change row above);
- `checkoutId` is **stable across revisions** (D41): a newer revision replaces `content_digest` and `revision`, never the id.

## Options

| Decision | Options | Chosen |
|---|---|---|
| Key of the row | `checkoutId` (unique mint) or `basketId` | **`basketId`** + one row: the handover is keyed by it (basket D32, HAND-4), a newer revision re-prices the same checkout (D25), and `checkoutId` is not on the wire for the client to address (D41) |
| Storage shape | columns per handover field, or the accepted payload as one JSONB document + the fields the queries need | **JSONB document** for the handover (`application.yml:10-19` already configures the JSONB mapper) with `state`, `revision`, `content_digest`, `checkout_id` as columns — the payload is a snapshot nothing queries inside, and the fields that are read are the ones promoted |
| Concurrency | `@Version` on the row, or a `SELECT … FOR UPDATE` | **`@Version`**, the basket's own mechanism (`CONCURRENT_MODIFICATION`, D62) — the same client retry story on both pages |
| Receipt durability | store `checkoutId` and recompute the receipt, or store nothing and mint on load | **store `checkout_id`** — a second mint after a restart would answer a different id for the same handover, which is the replay's whole failure mode |
| The in-memory map | keep as a cache in front of the row, or delete | **delete** — a cache with no invalidation across two pods answers two receipts; the row is the only authority |

## Test scenarios

| # | Given → When → Then |
|---|---|
| T1 | given no checkout for `B-7f3a`, when the basket hands over `revision 5` with digest `d`, then `checkout_process` holds one row in state `open` with `revision 5`, `content_digest d`, a fresh `CO-<8hex>`, and the receipt equals the handover's id and revision |
| T2 | given T1, when the same handover (same digest, same revision) is accepted again, then the answer is the **same** `CheckoutHandover`, the row is unchanged and no second row exists |
| T3 | given T1, when a handover with `revision 4` arrives, then `ShoppingException` `HANDOVER_STALE` is raised and the row is **byte-identical** (state, revision, digest, checkout id, `version` unchanged) |
| T4 | given T1, when the service is restarted and the same digest is replayed, then the answer carries the **same** `checkoutId` — the row, not the process, remembers it |
| T5 | given T1, when a handover at a **newer** revision with a different digest arrives, then it is accepted and the row's `content_digest` and `revision` are replaced while `checkout_id` stays — the edit is not swallowed and the id is stable across revisions |
| T6 | given T1, when two accepts of the same digest run concurrently, then one row exists and both answers carry the same `checkoutId` (`@Version` retry, or one losing with `CONCURRENT_MODIFICATION` and its retry landing on T2) |
| T7 | given a checkout in `confirmed` (the order frozen) and a newer handover for the same `basketId`, when it is accepted, then `ShoppingException` `CHECKOUT_FROZEN` is raised and the row is **byte-identical** — same `order_body`, `order_hash`, `placed_at`, `paid_total`, `revision` and `version`; the same holds in `ordered`, and the basket's route answers `422 CHECKOUT_FROZEN` |
| T8 | given T1 with a saved recipient, when the confirm passes the guard and the payment confirmation, fulfilment accepts the order and the checkout reaches `ordered`, then `last_recipient` holds one row for that `customerId` with that recipient, written in the same transaction as the `ordered` transition — a definite fulfilment refusal that releases the checkout to `open` leaves no row, and the `ordered` retry writes none (one row per `customerId`, upserted; D42) |
| T9 | given a checkout in `confirmed` and fulfilment answering `422 ORDER_INCOMPLETE`, when the refusal is recorded, then the row is back in `open` with `order_body`, `order_hash`, `placed_at` and `paid_total` cleared, while a `503` leaves it `confirmed` with all four untouched (D38) |

T1-T5 are the change's own acceptance rows; T6 is the one the map could not have failed and the row can; T7 and T8 are the
two writes the freeze and the next-visit prefill depend on (`CHECKOUT_FROZEN`, `last_recipient`).

## Risks & open points

| ID | Statement |
|---|---|
| R-15-1 | the row is now the single authority for a receipt, so a lost database takes the checkout with it — the basket is untouched (HAND-6), and the customer re-enters from the basket rather than losing content |
| R2 | `handover` as a JSONB document means a field added to `Handover` appears without a migration and is read by nobody until an element asks for it; a **removed** field breaks a read of an old row, so `Handover` may only be widened |
| R-15-2 | no risk of its own: `log.md` D24 answers `log.md` Q15, and this element stores both facts it decides (the recipient and the delivery choice), so the reading needs no second migration and `Q15` is **not open** |
| Q22 (new) | does the accepted `Handover` document stay on the row after `ordered`, or move to the order? Recommended: **stay**, immutable, because element 05's second key (the last-used recipient per `customerId`, element 05 RULE-1) is written at order creation from this checkout's recipient and handover, and element 08's baseline — `handoverTotals` and each line's `handoverPrice`, which every `difference` is computed against — is read from it; fulfilment keeps no money (fulfillment D5) |

Ids in this table are element-local (`R-15-n`): `log.md`'s R1 — the payment gap, closed by D15 — and `log.md` D24 sit in the folder's register and are cited by reference here, never restated. `R2` and `Q22` keep the ids the earlier passes gave them.

## Handoff
- Goal: shortest path from accepted spec to implementation.
- Plan: `implement-change` (executor `general`; every place in the change list plus changed/new
  test scenarios; `checks` = build + test of the touched packages) → `review-branch` (executor
  `review`; the whole diff against this element, its test scenarios as the acceptance rows; no
  `checks`).
- Execution: after Step 7 closes the spec ticket, dispatch `plan`, then `implement`, each as a
  subagent. No operator question sits between the two stages — a tripped precondition in either
  skill still reaches the operator.
