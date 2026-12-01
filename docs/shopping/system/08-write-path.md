## 8 The write path, and what a read costs

Both slices store their aggregate as one JSONB document per row. Everything below follows from that one
choice: a change is one row update, a read is one row plus whatever the offers answer, and the columns
beside the document are the only ones a query can filter on.

<!-- evidence: services/shopping/src/main/resources/db/changelog/0001-basket.yaml:3-4, services/shopping/src/main/java/shop/shopping/basket/DocumentBasketRepository.java:117-128, services/shopping/src/main/java/shop/shopping/checkout/DocumentCheckoutProcessRepository.java:27-40 -->

### 8.1 A basket command, step by step

1. The route hands a basket identity and a caller to the service.
2. The service loads the row and rehydrates the aggregate from the document. A row that does not exist, or
   whose stored customer is not the caller, is `BASKET_NOT_FOUND`.
3. The aggregate decides. It refuses, or it mutates and bumps its revision, and a mutation that is history
   records a domain event in the aggregate's own buffer.
4. The answering path re-reads the offers the basket holds, applies each answer through the ingestion
   path, and stores the document only if the command or the pull changed it.
5. The repository copies the buffer, clears it, writes the row and then publishes every event once — so a
   failed write cannot publish a fact twice.

<!-- evidence: services/shopping/src/main/java/shop/shopping/basket/BasketService.java:285-298, services/shopping/src/main/java/shop/shopping/basket/BasketEditor.java:189-197, services/shopping/src/main/java/shop/shopping/basket/DocumentBasketRepository.java:33-35, services/shopping/src/main/java/shop/shopping/basket/DocumentBasketRepository.java:60-70 -->

The ordering in step 5 is the reason the row is written before the events are published: an event that
reached a listener before the row it describes existed would describe a state nobody can read.

### 8.2 A checkout command, and the one row it writes

The checkout has no event buffer and no projection: one command, one row, one transaction.

1. The route hands the basket id, the token's subject and the body to `CheckoutProcessService`.
2. The service loads the row by `basket_id`, and a row that does not exist or whose customer is not the
   subject is `404 CHECKOUT_NOT_FOUND` — never a `403`.
3. A write route refuses a checkout that is not `open` with `422 CHECKOUT_NOT_OPEN` before it touches the
   aggregate; the read alone answers in every state.
4. The editor decides, the adapter writes the row with its `@Version`, and the answer is the **whole view**
   of that row, re-priced — so a client re-renders from one payload instead of merging its own state.

<!-- evidence: services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:104-138, services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:514-525, services/shopping/src/main/java/shop/shopping/checkout/DocumentCheckoutProcessRepository.java:37-39 -->

The confirm is the one write whose order a reader must know, because the row's four frozen columns —
`order_body`, `order_hash`, `placed_at`, `paid_total` — are written together and cleared together. A
definite fulfilment refusal clears all four and returns the row to `open`; nothing else writes them.

<!-- evidence: services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessEditor.java:128-153, services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessEditor.java:177-195, services/shopping/src/main/resources/db/changelog/0003-checkout-process.yaml:54-65 -->

### 8.3 The revision is not the version

Two counters move for different readers in the basket, and confusing them is the easiest mistake to make
here. The checkout carries the same pair, with the same split.

| Counter | Moved by | Read by |
|---|---|---|
| `revision` | every mutation of what the customer can see: quantity, selection, seller, availability, title, picture, price, and each handover | the handover's identity and the confirm's `409 HANDOVER_STALE` |
| the row's `@Version` | every stored document, freshness included | the optimistic lock, so a write composed from a stale read fails |

A basket read that finds the same content but a newer `readAt` is stored — the next older answer must be
discarded — and it consumes no revision, because freshness is not a mutation. On the checkout nothing is
written by a read at all, so its `@Version` moves only on a real command.

<!-- evidence: services/shopping/src/main/java/shop/shopping/basket/BasketEditor.java:180-197, services/shopping/src/main/java/shop/shopping/basket/BasketItem.java:120-134, docs/specs/basket/log.md:129, services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcess.java:20-33 -->

### 8.4 What a read costs

A basket render is one row read, one batched offer read and, when anything moved, one row write. A checkout
render is one row read, one batched offer read and no write: the re-pricing and the guard are pure, and the
verdict is never stored, which is why no column holds it.

<!-- evidence: services/shopping/src/main/java/shop/shopping/basket/BasketService.java:262-271, services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:214-228, services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcess.java:17-18 -->

Two properties of the read path are worth stating because they are requirements rather than side effects:
a read that fails greys its row instead of failing the aggregate, so a provider outage still renders; and a
read that answers in another currency keeps the last-known prices and marks the row `stale`, because a
conversion is impossible by construction. On the checkout the same two facts appear one level up: a failed
offer read leaves the line `stale` and still answers a difference, and the confirm — not the read — is what
refuses `OFFER_DETAILS_MISSING`.

<!-- evidence: docs/specs/basket/log.md:113, services/shopping/src/main/java/shop/shopping/basket/BasketItem.java:136-156, services/shopping/src/main/java/shop/shopping/checkout/CheckoutRepricing.java:22-28, services/shopping/src/main/java/shop/shopping/checkout/CheckoutGuard.java:18-21 -->

### 8.5 The one constraint the code does not carry

"One active basket per customer" is enforced by the schema, not by the service: a partial unique index on
the customer column, restricted to active rows. "One checkout per basket, ever" is the primary key of
`checkout_process` on `basket_id`, and "one last recipient per customer" is the primary key of
`last_recipient` on `customer_id` — three facts a reader can only find in the changelogs.

<!-- evidence: services/shopping/src/main/resources/db/changelog/0001-basket.yaml:41-47, services/shopping/src/main/resources/db/changelog/0003-checkout-process.yaml:11-27, services/shopping/src/main/resources/db/changelog/0004-last-recipient.yaml:10-19 -->
