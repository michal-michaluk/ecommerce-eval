# Part I — Calling the API

## 1 Purpose and scope

This guide is for the developer who has to call the shopping service. It states what each route accepts,
what it answers, what it refuses and what a client must do about a refusal. It does not explain how the
service is built — that is the system documentation — and it describes an order only as far as the wire
carries one: the service creates it, hands it to fulfilment and answers its reference, and knows nothing
about what happens to it afterwards.

<!-- evidence: docs/specs/basket/index.md:7-8, docs/specs/checkout/index.md:3-5, services/shopping/src/main/java/shop/shopping/checkout/package-info.java:4-9 -->

### 1.1 The shape of the interface

Ten routes, two resource hierarchies, no pagination and no batch endpoint:

| Route | What it does |
|---|---|
| `GET /baskets` | the caller's active baskets, creating the one they always own |
| `GET /baskets/{basketId}` | one basket: content, totals, delivery estimate |
| `PATCH /baskets/{basketId}/items/{offerId}` | set one row's absolute quantity, or add the offer |
| `PATCH /baskets/{basketId}/items` | remove one row, the selection, or everything |
| `PATCH /baskets/{basketId}/selection` | tick or untick one row, one seller's shipment, or all |
| `PATCH /baskets/{basketId}/checkout` | hand the selection over |
| `GET /checkouts/{basketId}` | the whole checkout page in one answer, re-priced, with the delivery options |
| `PATCH /checkouts/{basketId}/delivery` | replace the one delivery choice |
| `PATCH /checkouts/{basketId}/recipient` | replace the recipient and its invoice block |
| `POST /checkouts/{basketId}/confirmation` | the guarded action: create the order, or replay the one that exists |

<!-- evidence: services/shopping/src/main/java/shop/shopping/AppConfiguration.java:70-85 -->

Five decisions shape everything a client does with it:

- **Reads are `GET`, every update is `PATCH`, and only the guarded action is a `POST`.** A command that
  states an absolute quantity or a whole block is idempotent by construction; the one command that creates a
  resource states its idempotency in the answer (`201` first, `200` with `duplicate: true` on a repeat).
- **Every basket route re-reads the offers.** A command's answer is the basket as the catalog describes it
  now, not as it was when the row was added — so a client never has to re-read after a command.
- **Every checkout `GET` and `PATCH` answers the whole view.** A successful `PATCH` returns the same body the
  read does, so one payload per render and no merging of optimistic client state; the confirmation alone
  answers the order and its reference, because that is the one thing it exists to produce.
- **`basketId` is the only identity a client calls by.** The checkout is keyed by its basket and one basket
  has one checkout, ever; `checkoutId` is answered because the confirmation screen shows it as the order
  number, and it is never a path parameter.
- **There is one error body per shape.** Every refusal carries an `error` code and the values it refuses,
  never a message; the statuses and the body shapes are listed in chapter 3.

<!-- evidence: docs/specs/basket/log.md:96, services/shopping/src/main/java/shop/shopping/basket/BasketService.java:281-298, services/shopping/src/main/java/shop/shopping/checkout/CheckoutProcessService.java:104-138, docs/specs/checkout/11-checkout-http-api.md:18-18 -->

### 1.2 What this service is not

It is not a catalogue: an unknown offer is a `404`, and the only offers it knows are the ones a deployment
seeds into the fixture that stands in for the catalogue read. It is not a reservation: nothing it does holds
stock, and an add is a statement of intent. It is not a shop either: the checkout creates one order and
archives the basket behind it, and the order's later life — pick list, parcels, carrier states — belongs to
fulfilment, which this API never reads back.

<!-- evidence: services/shopping/docs/offer-fixture.md:3-7, services/shopping/src/main/java/shop/shopping/basket/BasketEditor.java:117-126, services/shopping/src/main/java/shop/shopping/kernel/BasketArchive.java:4-14 -->
