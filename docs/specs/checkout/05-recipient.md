# 05 — Recipient

**Role:** **Process-owned value** — the `Odbiorca przesyłki` block of the checkout, owned by this slice and reused on the
next visit. It is not a `Definition` and not an `Editor` of its own: it is the mutable data of `CheckoutProcess` (element 03),
replaced wholesale by each edit, and it survives a re-pricing untouched (D14, D24). Reuse
across the *next* visit needs a second key beside the one keying `CheckoutProcess`: the basket it hangs on is archived after the
order (D23), so RULE-1 keeps a last-used recipient per customer as well.

**Provenance:** the block is the capture's first section — `checkout.json checkout.recipient`: `name` "Michał Michaluk",
`addressLines` `["Żwirki i Wigury 7/9", "54-621 Wrocław", "Polska"]`, `phone` "+48504773082", `changeAction` "ZMIEŃ ADRES",
`invoice` a checkbox labelled "Chcę otrzymać fakturę" with the helper "Jeżeli w tym kroku nie podasz NIP-u i innych danych
firmowych, możesz nie otrzymać faktury za ten zakup". "we can present him the previews customer data invoicing data, so he
doesn't need to fill them one more time" `[SRT 76]`, "we have it, we can present the previous one" `[SRT 83]`, "you need feel
some data about the customer delivery location and invoicing stuff" `[SRT 82]`. Invoicing is **captured and carried** — no NIP
checksum, no VAT, no invoice document (**D12**); the address and phone are **owned by checkout** and the CRM read is one
(mocked) source (**D14**, D11). The two shapes it must feed are fulfilment's `Invoicing(buyerName, nip, address)`
(`services/fulfillment/src/main/java/shop/fulfillment/kernel/Invoicing.java:11`) and `Address(street, city, postalCode,
country)` (`.../Address.java:8`).

**Definition:** who receives the parcel and, when the customer wants a document, who the buyer is: a name, one postal address,
a phone, and — behind a flag — a `buyerName` and a `nip`. One recipient per checkout: several saved addresses are deferred
(`index.md` §Scope; `[SRT 83]` shows the idea, no material fixes its shape).

## Instance A — a private person, no invoice

```yaml
name: "Michał Michaluk"                     # checkout.json checkout.recipient.name
address:                                    # checkout.json checkout.recipient.addressLines
  street: "Żwirki i Wigury 7/9"
  city: "Wrocław"
  postalCode: "54-621"
  country: PL                               # rendered "Polska" in the capture
phone: "+48504773082"                       # checkout.json checkout.recipient.phone, verbatim
invoice: false                              # checkout.json checkout.recipient.invoice.checked
buyerName: null
nip: null
```

## Instance B — the same person buying for a company

```yaml
name: "Michał Michaluk"
address:
  street: "Żwirki i Wigury 7/9"
  city: "Wrocław"
  postalCode: "54-621"
  country: PL
phone: "+48504773082"
invoice: true                               # checkout.json checkout.recipient.invoice.label
buyerName: "Bottega AI Sp. z o.o."          # illustrative — the capture opens no company field
nip: "6761234567"                           # illustrative, the value fulfilment's own example uses
```

`invoice` is the flag under three spellings across the slice — `invoice` in `CheckoutProcess`
(`docs/specs/checkout/03-checkout-process.md` §Instance B), `invoicing.needed` in the guard's state (element 10 §Interface),
and `invoice.needed` on the wire (element 11 §3, the name a client sends). One value; this element names the concept's own
field `invoice`, the same word the aggregate uses, and it does not rename the other two. The company fields are illustrative because the capture shows only the checkbox that would
reveal them (`checkout.json notPresent`: "invoice company fields (NIP, company name) — only the checkbox"). Nothing
paraphrases a real customer: the name, address and phone are the capture's own values.

## Behaviour

| Operation | Precondition | Effect |
|---|---|---|
| `SaveRecipient(name, address, phone, invoice, buyerName, nip)` — element 03's one write, listed for the effect on this value | every required component non-blank (RULE-2, RULE-3) | the recipient replaced whole; no partial edit exists |
| the invoicing half of that same `SaveRecipient`, `invoice: true` | `buyerName` and `nip` non-blank (RULE-5) | the invoicing half replaced; `invoice: false` clears both (RULE-4) |
| `Prefill(fromRead)` | checkout holds no recipient yet | the data shown, from the `last_recipient` store of the previous order or, when that store is empty, from the CRM read; an already-held recipient is never overwritten (RULE-1, RULE-7) |
| `Reprice(newHandover)` — element 03's operation, listed for the effect on this value | a newer handover arrived | no write: the recipient is **kept**, because it never came from the handover (D24) |

The recipient **is** a checkout event: element 03's `SaveRecipient` emits `recipientSaved` — the board lane's own
`invoicing data picked` card (`docs/raw/ecommerce-eventstorming.jpg`, `index.md` §Input materials row 1; element 03 §Domain
events) — and the stored data is read when the order is composed (element 06) and reported to the CRM (D11, `[SRT 95-96]`).

## Domain rules

- **RULE-1 One recipient, owned here, kept under two keys.** `CheckoutProcess` holds exactly one recipient, keyed by
  the `basketId` of the handover it belongs to; it is written by the customer and read by the order composition. Beside it the
  slice keeps the customer's **last used recipient** in its own `last_recipient` store, keyed by `customerId`, written in the
  same transaction as the `ordered` transition (element 03 RULE-13; element 15 §Change list creates the store) and read by the
  prefill of the next checkout — a checkout's own store, not a CRM one. Writing it at `ordered` rather than at the freeze keeps
  a checkout released to `open` by a definite fulfilment refusal from leaving behind a recipient for an order that does not
  exist (D38, D42). Both keys are needed for D14's
  two halves: "stored with the order-in-progress" is the
  `basketId` key, "reused on the next visit" is the `customerId` key, because the basket a checkout hangs on is archived by
  the order (D23) and a new basket would otherwise start with an empty form. The CRM is **one source of a prefill**,
  never the owner: checkout keeps no pointer to a CRM record, and a CRM outage costs the customer nothing but that read
  (D14, D11). Several addresses per customer are deferred (`index.md` §Scope).
- **RULE-2 Name and address components are non-blank.** `name`, `street`, `postalCode`, `city` and `country` must each carry
  text — the address parts because fulfilment refuses a blank one with `422 ORDER_INCOMPLETE` naming the field
  (`.../Address.java:8-19`), the name because the capture shows a named recipient and fulfilment's `Invoicing` refuses a blank
  `buyerName` (`.../Invoicing.java:13-16`). No format is checked: no postal-code pattern, no street grammar, no country
  vocabulary (D12 captures, it does not validate).
- **RULE-3 Phone is required and kept verbatim.** A delivery needs a way to reach the receiver — we "have an obligation as a
  company to deliver those goods to you" `[SRT 89-90]` — and the capture shows the number without any change action, i.e.
  always present (`checkout.json checkout.recipient.phone`). The value is stored exactly as typed: no normalisation, no
  country-code guess, no digit-count check (D12).
- **RULE-4 `invoice: false` means both invoice fields are absent — and a payload that carries them is tolerated and ignored.**
  Source: D12 (capture and carry, validate nothing) and `checkout.json checkout.recipient.invoice.checked: false` with no
  company field on the page (`notPresent`). The rule is **tolerant**: a request that still sends `buyerName` or `nip` with the
  flag off is accepted and both are dropped, so the order carries the consumer reading below. It is never a refusal: the
  refusal codes for invoicing exist (`INVOICING_DATA_INCOMPLETE` — element 10's C4, element 11's `422`), and none of them is
  earned here — the customer stated no invoice, so there is nothing incomplete about the data.
- **RULE-5 `invoice: true` requires `buyerName` and `nip`.** Both non-blank: an invoice request without a tax id asks us to
  print a document we cannot print. Note the capture's helper is *weaker* than this rule — it warns that a missing NIP may cost
  the invoice rather than refusing the request (`checkout.json checkout.recipient.invoice.helper`); the stricter reading is
  taken because a silently not-issued invoice is the failure `[SRT 91]` "it is important that we validate everything" rules
  out. The consumer order stays representable as `nip: null` (`.../Invoicing.java:9-18`) — that is `invoice: false` (RULE-4),
  never an invoiced request without a tax id.
  **Cross-document note.** Element 06's failure table has a row "a consumer order without a `nip` | allowed — `nip: null` is
  the named absent state" (`docs/specs/checkout/06-order.md:134`). That row states what **fulfilment** tolerates
  (`Invoicing.java:17-19`), and it is unreachable through this slice: element 10's guard refuses `INVOICING_DATA_INCOMPLETE` on
  C4 (`10-checkout-guard.md` §Decision — the five conditions) and element 11 answers `422 INVOICING_DATA_INCOMPLETE` before an
  order exists (`11-checkout-http-api.md` §3), so no composition ever sees an invoiced request without a `nip`. RULE-5 is the
  rule; element 06's row describes a wire shape, not what checkout may send.
- **RULE-6 Same address for delivery and invoicing.** One address serves both: it is `delivery.location.address` when the
  chosen method is a `kind: address` entry (stored as `ADDRESS`, element 04 RULE-3), and always `invoicing.address`. A separate
  invoicing address would be a second address concept, which the deferred list excludes.
- **RULE-7 The recipient survives a newer handover.** A newer `revision` re-prices the handover (D31) and never touches the
  recipient — it does not travel in the handover at all (`services/shopping/src/main/java/shop/shopping/kernel/Handover.java:43`
  carries `customerId`, no address, no phone, no invoice flag). D24: recipient kept, delivery choice re-validated.
- **RULE-8 The prefill never degrades a held value.** A CRM read may fill an empty recipient; it may never replace, merge into
  or blank the recipient the customer already edited in this checkout. The read is never a precondition: a failing CRM answer
  leaves an editable empty form (D11, `index.md` §Context).

## Mapping to the order

| Order field | Source | Rule |
|---|---|---|
| `invoicing.buyerName` (`.../Invoicing.java:11`) | `recipient.buyerName` when `invoice: true`; `recipient.name` when `false` | RULE-4, RULE-5 — the consumer order still needs a non-blank buyer name |
| `invoicing.nip` | `recipient.nip` when `invoice: true`; `null` when `false` | RULE-4 — the named absent state fulfilment allows |
| `invoicing.address` | `recipient.address` — `street`, `city`, `postalCode`, `country` | RULE-2, RULE-6 |
| `delivery.location.address` | `recipient.address`, only when the chosen method is a `kind: address` entry — stored and composed under kind `ADDRESS` | RULE-6, element 04 RULE-3 |
| `delivery.location.pointId` | not from this element — a `kind: point` delivery (stored and composed under kind `PICKUP_POINT`) carries the point id and no address | element 04 RULE-3 |

Nothing else of the recipient crosses: the receiver's `name` and `phone` reach the order only as `buyerName` (and only for a
consumer), because fulfilment's `Delivery`, `DeliveryLocation` and `Invoicing` carry no receiver name and no phone
(`.../Delivery.java:8`, `.../DeliveryLocation.java:13`, `.../Invoicing.java:11`).

## State diff — A → B

```diff
  invoice: false
- buyerName: null
- nip: null
+ invoice: true
+ buyerName: "Bottega AI Sp. z o.o."
+ nip: "6761234567"
# the name, address and phone are unchanged: invoicing is a flag over the same recipient
```

## Open questions

| ID | Question | Recommendation |
|---|---|---|
| Q-05-1 | how is `country` represented — the capture's "Polska", an ISO-3166 alpha-2 code, or both? | **ISO-3166 alpha-2 (`PL`)**, as fulfilment's own example writes it (`docs/specs/fulfillment/01-order.md`), and let element 01 render "Polska". One representation in the payload, one place that renders it |
| Q-05-2 | may a `nip` be stored when `invoice: false` for later reuse? | **No** — RULE-4 drops it. The flag is the customer's statement about *this* order, and remembering a tax id turns the recipient into a business-identity store no source describes |

## Recommendations

1. **Model the recipient as one value replaced whole**, never as fields patched one by one — it makes both rules that matter
   (RULE-4, RULE-5) decidable in a single place and gives the CRM prefill one write to lose a race with.
2. **Test the divergence first:** the capture's helper tolerates a checked box without a NIP, RULE-5 refuses it. A test with
   `invoice: true, nip: null` pins the reading before anyone "fixes" it back to the capture's wording.
3. **Never derive `buyerName` from the CRM** — for a consumer order it is the recipient's own name (RULE-4), and any second
   source of a name is a second truth about who bought.
