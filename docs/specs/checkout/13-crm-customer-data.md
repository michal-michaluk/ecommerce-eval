# 13 — CRM customer data

**Role:** the customer record the checkout reads from, writes to, and reports the order to. Three operations, no fourth:
`getCustomerData` (address and order history), `updateCustomerData` (contact data), `ordered` (the order exists) — the board's
annotation, not the checkout state of the same name (D25, element 03 RULE-13). The three names
are the board's own annotations under the lane (index.md §Input materials row 1, magenta `crm`), and **no schema for any of them
exists anywhere** — not in the repository, not in the materials (D11, `index.md` §Input materials row 15: "missing — port with
fixture").

**Consequence, and the whole shape of this element:** the port shape is **designed here**, field by field, from the only customer
data any material carries — `docs/raw/materials/checkout.json` `checkout.recipient` — plus D12 (invoicing is captured and carried)
and D14 (checkout owns the recipient address and phone; the CRM is one optional source). No CRM schema is invented, no client is
written: the increment ships the port and a fixture adapter (D11), exactly as the basket ships `OfferCatalog` behind
`FixtureOfferCatalog` (`basket/FixtureOfferCatalog.java:39`, basket D38).

**Why the CRM cannot be on the checkout's critical path (D14).** The recipient address and phone are checkout's own, stored with
the order-in-progress and reused on the next visit; the CRM read is one source that may answer nothing. So the whole of this
element is **best-effort by construction**: every operation has a defined behaviour when the CRM does not answer, and none of
them can refuse a checkout — **when the CRM is down the checkout works from its own stored recipient** (§Failure modes cites
this rule and never restates it).

**Spec artifact:** none on the wire — there is nothing to prove against, because no CRM contract exists to prove against. The
fixture below is the executable stand-in, and the one observable fact is proven where it belongs: element 11 step 15 saves a
recipient and its `200` answers the block whole, because the checkout stores it itself (D14, §Why the CRM cannot be on the
checkout's critical path) and no CRM answer can take it away.

## Port

Declared in the checkout slice, package-private, implemented by the fixture adapter beside it
(`docs/arch/microservice-java-spring/code-structure.md:77-98`; a secondary port is a slice's own, `structure.slice-package-private`).

```text
CustomerData.getCustomerData(CustomerId) → CustomerProfile
CustomerData.updateCustomerData(CustomerId, Contact) → void
CustomerData.ordered(CustomerId, OrderedOrder) → void

refusals: CRM_UNAVAILABLE — one code for every way the CRM does not answer (timeout, 5xx, 401/403, a body that does not read).
          It never reaches the wire; each caller maps it to "keep going" (below).
```

The three operation names are fixed by the board; nothing else about them is (D11). They are `void` where the CRM has nothing to
answer with, and a read that answers `CustomerProfile` rather than a nullable value — "the CRM knows nobody" is `CustomerProfile`
with every component absent, so no caller branches on `null` versus "absent field".

## `CustomerProfile` — what the read carries

Every component is optional, and absent means exactly "the CRM did not say" — never a value to fabricate (the rule basket 08
applies to an offer observation).

| Field | Type | Origin in the material | Used for |
|---|---|---|---|
| `name` | string, absent when unknown | `checkout.recipient.name` (`Michał Michaluk`) | pre-filling `recipient.name` on the first visit; the saved recipient always wins afterwards (D14) |
| `phone` | string, absent when unknown | `checkout.recipient.phone` (`+48504773082`) | pre-filling `recipient.phone`; no format check, no material fixes one |
| `address` | `Address` — **four components**: `street`, `postalCode`, `city`, `country` (`services/fulfillment/src/main/java/shop/fulfillment/kernel/Address.java:8-21`), absent when unknown | the four components as the CRM holds them; the capture's three display lines (`checkout.recipient.addressLines` — `Żwirki i Wigury 7/9`, `54-621 Wrocław`, `Polska`) are **derived from** them for display and never parsed back | pre-filling `recipient.address`; the CRM owns the four components, so no adapter parses a display string (**D40**) |
| `orderHistory[]` | array, empty when the CRM said nothing | nothing in the material (`checkout.json` `notPresent`) | the customer's own data and future increments only: **nothing in this increment renders it** — element 02 has no “previous orders” block (§Absent by decision, Q-02-2) — and it is never a checkout decision |
| `orderHistory[].placedAt` | instant | — | ordering of the history |
| `orderHistory[].orderHash` | string | — | the identity a repeat is recognised by (element 12 §`orderHash`) |
| `orderHistory[].state` | `reported` \| `processing` \| `delivered` — the CRM's own three labels, **not** fulfilment's seven wire names (`services/fulfillment/src/main/java/shop/fulfillment/kernel/ProcessingState.java:11-19,37-43`: `pending`, `assigned`, `picking`, `packed`, `readyForDelivery`, `onHold`, `delivered`) | — | display only; `ordered` is the checkout's state and the board's event (D25, element 03 RULE-13), and fulfilment owns the real state machine (fulfillment 11 §Snapshot) |

The history deliberately carries **no money**: prices stay in checkout (index.md §Properties, fulfillment D5's own rule), and a
port that carried them would become a second place where an order's value can be read — and disagree.

## `Contact` — what the write carries

| Field | Type | Required | Provenance |
|---|---|---|---|
| `name` | string | yes | the recipient's name the customer saved |
| `phone` | string | yes | the recipient's phone |
| `address` | `Address` | yes | the recipient's address, the four components — the same `Address` shape the read answers and fulfilment requires (**D40**) |

Exactly the recipient block of element 11 §3, and nothing else: the invoicing flag, `buyerName` and `nip` are **not** contact data
— they are captured and carried to the order only (D12), and a NIP written to a customer record would be a company fact the
customer never agreed to store.

## `OrderedOrder` — what `ordered` reports

| Field | Type | Why |
|---|---|---|
| `orderHash` | string | the order's identity, the same value fulfilment keys intake on (element 12) |
| `placedAt` | instant | the instant the guarded action passed `[SRT 85-91]` — when the purchase became an obligation |
| `processingId` | string | fulfilment's processing, so a CRM-side support question can be answered from either system |
| `lines[]` (`productNumber`, `quantity`) | array | what was bought; no prices, no names — names live in the catalogue and prices in checkout |
| `total` | `Money` | the amount the customer paid, as checkout computed it (basket D34 shape, PLN) |

`total` is the one money value that crosses **to** the CRM. It is not a second price authority: it is a statement of what
checkout charged, written once with the order and never read back into a calculation (see Q18).

## Failure modes — none of them can refuse a checkout

| Operation | CRM outcome | Checkout outcome | Register |
|---|---|---|---|
| `getCustomerData` | answers | the absent fields pre-fill the recipient block on the first visit; a saved recipient is never overwritten (D14) | D14 |
| `getCustomerData` | `CRM_UNAVAILABLE`, **first visit** (the checkout holds no recipient) | the page opens with an **empty** recipient block and the customer fills it in; one logged fault; nothing else changes | D14 |
| `getCustomerData` | `CRM_UNAVAILABLE`, **any later visit** (the checkout already holds a recipient, D14) | the **stored** recipient is answered unchanged and the read is not retried — §Why the CRM cannot be on the checkout's critical path, applied to the outage | D14 |
| `getCustomerData` | answers nobody | identical to unavailable on a first visit: an empty block, no error surfaced | D14 |
| `updateCustomerData` | answers | — | D11 |
| `updateCustomerData` | `CRM_UNAVAILABLE` | `PATCH …/recipient` **still answers `200`**: the recipient is checkout's own (D14); the write is logged and **not** retried, because the next save carries the whole block again and a queue would be a second write model | D14, D11 |
| `ordered` | answers | — | D11 |
| `ordered` | `CRM_UNAVAILABLE` | the checkout stays `ordered` and the order stays accepted: the CRM report is a notification, never a two-phase commit. Logged; **never** rolled back, **never** retried into the customer's request | D11, D13 |

The one rule behind the table: **the CRM never holds a veto.** Every failure is a log line and a degraded display; the only system
that can refuse a checkout is the guard (element 10) and fulfilment (element 12).

## Fixture adapter

`FixtureCustomerData` in the checkout slice, seeded per test and per cluster run, active until a real client exists (D11). It is
also the fault injector the failure rows above need:

| Seed | What it answers |
|---|---|
| customer `C-42` | `name: "Celina Klient"`, `phone: "+48504773082"`, the address as four components — `street: "Żwirki i Wigury 7/9"`, `postalCode: "54-621"`, `city: "Wrocław"`, `country: "PL"` (the capture's three lines are these four rendered, D40) — and `orderHistory: []` |
| customer `C-43` | no name, no phone, no address, `orderHistory: []` — the "knows nobody" case |
| customer `C-42` with a checkout that already holds a recipient | the CRM's `C-42` answer, and the checkout must answer its **stored** block instead — the seed that makes D14's guarantee falsifiable |
| any customer, with the fault `crm: unavailable` | `CRM_UNAVAILABLE` on all three operations — the failure rows above |
| `updateCustomerData`, `ordered` | record what was written, so a test can assert that a save reached the adapter and that a failed save did not change the checkout |

Two customers and one fault switch, not a dataset: the port is what this element fixes, and a richer fixture would start to look
like an invented CRM.

## Open questions

| ID | Question | Recommendation |
|---|---|---|
| Q18 (new) | does `OrderedOrder.total` belong in the port, or should the CRM carry no money like fulfilment does? | **Keep `total`.** The CRM's order history is the customer's own view of what they paid, and the alternative — a history the customer cannot reconcile with the confirmation page — is worse than one statement of an amount that is never read back. If the CRM ever needs a price authority, that is a new element, not a widened field |
| Q19 (new, **answered — D40**) | is `address` one string or four components in the CRM? The material shows three display lines, fulfilment needs four components | **Four components** — `street`, `postalCode`, `city`, `country`, the shape fulfilment's `Address` requires (`Address.java:8-21`). The port carries them and nothing else, so no adapter parses a display string; the three `addressLines` of the capture are **derived** from the four for display (`street`), (`postalCode city`) and (`country`) — a formatting step, never a parsing one, and the derived form is never read back |

## Recommendations

1. **Never let a CRM call sit between the customer and their order** — the port is best-effort by construction, and the fixture's
   fault switch is what keeps that true after the real client lands.
2. **Write the contact block whole** — a partial update needs a merge rule nobody specified, and the page always submits the block.
3. **Do not retry `ordered` inside the request.** A retry belongs to a worker with persistence, which is a different decision.
4. **Log the customer id, never the contact data** — a phone number and an address in a log line are personal data the operator
   never asked to collect, which is the rule the basket's own advice already follows: "neither line carries a token or a body"
   (`BasketErrorAdvice.java:50-54`).
