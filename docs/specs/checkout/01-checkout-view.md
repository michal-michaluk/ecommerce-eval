# 01 — Customer → Checkout view

**Role:** read model + one guarded command. The board's lane `checkout process` (`docs/raw/ecommerce-eventstorming.jpg`, read
directly — D1 rejects `docs/raw/materials/eventstorming.json`) carries the yellow actor sticky `customer` from which the blue
command `checkout` is issued, the read model `customer history: invoicing data`, the option/policy pairs `delivery method
options` / `delivery methods policy` and `payment method options` / `payment methods policy`, and below the boundary bar the
`ordered` crossing and the magenta `crm` (`index.md` §Input materials row 1). The delivery, recipient, invoicing and terminal-action behaviour of
`SRT 76`–`SRT 95` is reachable from this one screen; the payment half of `SRT 76`–`SRT 80` and the multiple saved addresses of
`SRT 83` are out of this increment (D2, D17, `index.md` §Scope — the deferred `Payment methods` row).

**Actor:** `Customer` — "if customer decides that it is going to the checkout" (`SRT 76`), the second-person of `SRT 82`–`SRT 83`.
The page is opened by a logged-in customer (`index.md` §Goal); the capture records no login state, no customer name in the header and
no step indicator (`checkout.json` `pageFurniture.noSession`), so the view renders none of them.

**Provenance:** one capture, `docs/raw/checkout.png`, transcribed field by field into `docs/raw/materials/checkout.json` —
`checkout`, `pageFurniture`, `derivedChecks`, `notPresent` (`index.md` §Input materials rows 4–5); behaviour from
`docs/raw/ecommerce-eventstorming.improved.srt` segments 76–108, authoritative per D8, both machine transcripts rejected
(D1, D8). The accepted artifact is [`prototypes/`](prototypes/README.md): 5 of its 7 stories are this view, screenshots in
[`prototypes/shots/`](prototypes/shots/), and the 20 values D19 accepted as normative. Where capture and decisions disagree the
decisions win: D17 keeps payment and discounts off the page, D19 supplies every string the capture does not carry.

## States → story map

5 states of this view; the remaining 2 stories are element 02. Full ids are the `__id` pins of
`prototypes/.storybook/stories/checkout.stories.js` and the `start` / `expect` values of `prototypes/.storybook/flows.json`.

| state | story id | what the customer sees | click leads to |
|---|---|---|---|
| the capture verbatim, minus the blocks D17 removed | `checkout-default--default` | title `Dostawa i płatność`; `Odbiorca przesyłki` card; `Przesyłka 1 z 1` for `162,92 zł`; the chosen `Allegro One Box` at `0,00 zł (SMART)`; `Podsumowanie` with `Razem 162,92 zł`; enabled `KUPUJĘ I PŁACĘ` | `ZMIEŃ ADRES` → recipient edit · `POKAŻ WIĘCEJ METOD DOSTAW`, `Sprawdź`, `Zmień punkt` → delivery options · `KUPUJĘ I PŁACĘ` → `checkout-placed--default` |
| the method list open, one method refused | `checkout-delivery-options--default` | four rows, each labelled with element 04's `name` and each at its configured charged price — `Allegro Delivery` at the `Allegro One Box` point (`ALLEGRO_ONE_BOX`, chosen, `0,00 zł` under the struck `10,49 zł` and the `SMART` badge), `Kurier` (`COURIER`, `14,99 zł`, `dostawa 1–2 dni robocze`), `Punkt odbioru` (`PUNKT_ODBIORU`) and `Automat paczkowy` (`AUTOMAT_PACZKOWY`) at `0,00 zł`, the last greyed with `nie mieści się w punkcie odbioru`; the last two are element 04's **fixture-only** rows | the `ALLEGRO_ONE_BOX` row, `POKAŻ MNIEJ METOD DOSTAW` → `checkout-default--default`; `Kurier` and `Punkt odbioru` carry no target (prototype deviation 2) and `Automat paczkowy` has none because it is disabled |
| the recipient card as a form, invoice branch open | `checkout-recipient-edit--default` | seven fields, `Chcę otrzymać fakturę` checked, `NIP` and `Nazwa firmy` empty, `ZAPISZ` / `ANULUJ` | `ZAPISZ`, `ANULUJ` → `checkout-default--default` (the saved values are not stored by the gallery) |
| one unit price rose after the basket | `checkout-price-changed--default` | the notice `Cena produktu wzrosła od momentu dodania do koszyka.` with `97,93 zł → 104,93 zł za sztukę · +7,00 zł`, and `169,92 zł` in the shipment, `Wartość produktów` and `Razem` | same targets as `checkout-default--default` |
| the guard refused | `checkout-blocked--default` | `Nie możemy złożyć zamówienia` with three reasons, `Dostawa` and `Razem` rendered `—`, `KUPUJĘ I PŁACĘ` disabled | `POKAŻ WIĘCEJ METOD DOSTAW` → delivery options; the disabled action has no target |

The two failure branches of VIEW-12b are **not** among these states: the gallery has no failure story, so the message, the
support reference and the retry are specified here and rendered by no screenshot.

Gate of record is `npm run verify` (`prototypes/README.md`: 7 index entries in its run/gate block, 4 flows and 32 wired anchors,
0 uncovered, under §Coverage).

## Data shown

Every row traces to `checkout.json` or to the D19 value numbered in the third column. Amounts are `long amount` in tenths of a
grosz (`162,92 zł` = `162920`), never a rendered string (VIEW-13).

| Field | Source | Rule |
|---|---|---|
| page title | `checkout.json` `checkout.title` | `Dostawa i płatność`, the only heading above the blocks |
| recipient name, address, phone | `checkout.json` `checkout.recipient.name`, `.addressLines`, `.phone` | owned by checkout, reused on the next visit (D14) |
| address action | `checkout.json` `checkout.recipient.changeAction` | `ZMIEŃ ADRES`, opens the form state (VIEW-14) |
| invoice question, checkbox, helper | `checkout.json` `checkout.recipient.invoice.question`, `.label`, `.helper`, `.checked` | branch captured and carried, never validated (D12) |
| shipment heading | `checkout.json` `checkout.shipments[0].label` | `Przesyłka 1 z 1` — one card, one delivery for the whole checkout (D21) |
| seller line | `checkout.json` `checkout.shipments[0].seller`, `.sellerKind`, `.itemCount` | `2 produkty od UGREEN POLSKA · Firma`, no per-item text (VIEW-4) |
| shipment total | `checkout.json` `checkout.shipments[0].shipmentTotal` | `162,92 zł`, the card's own total |
| thumbnails | `checkout.json` `checkout.shipments[0].itemImages[0].count` | two placeholders, no product titles (`derivedChecks.ambiguities[1]`) |
| purchase-detail disclosure | `checkout.json` `checkout.shipments[0].expandAction` | `Rozwiń szczegóły zakupu`, collapsed and never opened (prototype deviation 3) |
| delivery banner | `checkout.json` `checkout.delivery.banner.text`, `.action` | `Wybierz wygodną dostawę Allegro Delivery!` + `Sprawdź`, shown only while the list is collapsed (VIEW-5) |
| chosen method, point, promise, distance, description, hours | `checkout.json` `checkout.delivery.chosen.method`, `.pointName`, `.pointAddress`, `.promise`, `.distance`, `.pointDescription`, `.openingHours` | the seven facts of the chosen row (VIEW-6) |
| change-point action | `checkout.json` `checkout.delivery.chosen.changePointAction` | `Zmień punkt`, opens the list state |
| delivery price pair | `checkout.json` `checkout.delivery.chosen.price`, `.smartPrice`; element 04's `listPrice` and `price` (D32) | `10,49 zł` struck, `SMART 0,00 zł` charged (VIEW-6) |
| list / collapse control | `checkout.json` `checkout.delivery.moreMethodsControl.label`; D19 #3 | `POKAŻ WIĘCEJ METOD DOSTAW` when collapsed, `POKAŻ MNIEJ METOD DOSTAW` when open |
| method rows | D19 #1; element 04's catalogue | one row per offered entry, labelled with the catalogue's own `name` — `ALLEGRO_ONE_BOX` → `Allegro Delivery` at the `Allegro One Box` point, charged `0,00 zł` under the capture's struck `10,49 zł` and the `SMART` badge; `COURIER` → `Kurier` with `na adres: Żwirki i Wigury 7/9`, charged `14,99 zł` and **not** struck; and the two fixture-only rows `PUNKT_ODBIORU` → `Punkt odbioru` with `Żwirki i Wigury 9 · 120 m od adresu` and `AUTOMAT_PACZKOWY` → `Automat paczkowy` with `Żwirki i Wigury 11`, each charged its configured `0,00 zł`. Every price is the entry's own `price`, never a rendered string (VIEW-6, element 04 RULE-2) |
| refused-method reason | D19 #2 | `nie mieści się w punkcie odbioru` — the policy's exclusion (seg 79) |
| notes row | `checkout.json` `checkout.delivery.purchaseNotes.label`, `.action` | `Uwagi do zakupu (opcjonalnie)` + `DODAJ`, rendering only (VIEW-15) |
| summary lines | `checkout.json` `checkout.summary.productValue`, `.delivery.before`, `.delivery.after`, `.total`, `.savings`, `.primaryAction.label` | `Wartość produktów`, `Dostawa`, `Razem`, `oszczędzasz`, `KUPUJĘ I PŁACĘ` (VIEW-9, VIEW-10) |
| price-changed notice | D19 #7, #8; element 08's `difference` (D33) | one of the two copies by direction — rise `… wzrosła …`, drop `… spadła …` — with the unit-price pair and its signed delta, or, for a delivery-only move, the `Dostawa` copy and `difference.delivery`; `same` renders nothing (VIEW-11, VIEW-11c) |
| blocked reasons | D19 #9–#13 | heading `Nie możemy złożyć zamówienia`, three reason/section pairs, closing line (VIEW-12) |
| failure message, support reference, retry | D34, D38 — no capture and no D19 value, because `checkout.json` `notPresent[0]` records that the page shows no error state | `Nie udało się złożyć zamówienia. Spróbuj ponownie.`, `Numer zgłoszenia` + the `checkoutId`, and `SPRÓBUJ PONOWNIE` (VIEW-12b) |
| form labels and actions | D19 #4–#6 | seven field labels, `ZAPISZ`, `ANULUJ`, empty `NIP` and `Nazwa firmy` (VIEW-14) |

## Display rules

**VIEW-1 — The page is three cards, one section inside the second, and one action.** Title, `Odbiorca przesyłki`, `Przesyłka 1 z 1`
with its `Dostawa` section, `Podsumowanie` with the primary action inside it. Nothing else is a block of the page: no site
navigation and no brand header (`checkout.json` `pageFurniture.chrome` records a wordmark and a footer only), no step indicator, no
login state (`checkout.json` `pageFurniture.noSession`); the prototype renders a neutral `checkout` strip instead of the wordmark,
a design-token call and not a capture fact (`prototypes/README.md:57`). The blocks themselves are
`checkout.json` `checkout.title`, `checkout.recipient`, `checkout.shipments[0]`, `checkout.delivery` and `checkout.summary` (D17).
The board's `checkout` command is this page's only terminal action (`SRT 85` — "terminal action to basically process the
checkout").

**VIEW-2 — The recipient block shows the stored recipient exactly.** `Michał Michaluk`, `Żwirki i Wigury 7/9`,
`54-621 Wrocław`, `Polska`, `+48504773082` and one action `ZMIEŃ ADRES` (`checkout.json` `checkout.recipient.name`,
`.addressLines`, `.phone`, `.changeAction`). The values are checkout-owned and reused on the next visit, the CRM read is one
optional source, so the block renders what the checkout holds and never a live CRM answer (D14). With no phone stored the phone
line renders `brak numeru telefonu` and the reason `podaj numer telefonu` beneath the action (D19 #12, #10;
`prototypes/.storybook/stories/_ui.js:154,156`) — the refused state of VIEW-12 is assertable on this card.

**VIEW-3 — The invoice branch is a question plus a control, and it names what is missing.** The question
`Potrzebujesz faktury do zamówienia?`, the checkbox and the helper sentence stand in every state (`checkout.json`
`checkout.recipient.invoice.question`, `.label`, `.helper`). The capture shows the box unchecked on the saved card
(`checkout.json` `checkout.recipient.invoice.checked`); the form state and the refused state render it checked
(`prototypes/.storybook/stories/_ui.js:159,189`; `checkout.stories.js:268`). Checked with `nip` and `buyerName` present, both
render (`_ui.js:162-163`) — no accepted state shows them filled, because the capture carries no company fields at all
(`checkout.json` `notPresent[3]`), so that branch is specified and not captured (D12). Checked and absent, the block shows
`brak NIP-u i nazwy firmy` (D19 #12) and the reason `uzupełnij NIP` (D19 #10; `_ui.js:167-169`). The data is captured and
carried — no NIP checksum, no VAT, no document (D12).

**VIEW-4 — The shipment card carries the label, the seller, pictures and one total, and no item.** `Przesyłka 1 z 1`,
`2 produkty od UGREEN POLSKA · Firma`, two photo placeholders, `Rozwiń szczegóły zakupu` and `162,92 zł`
(`checkout.json` `checkout.shipments[0].label`, `.seller`, `.sellerKind`, `.itemCount`, `.itemImages`, `.expandAction`,
`.shipmentTotal`). Item titles, quantities and line prices are behind the disclosure, which no state opens
(`derivedChecks.ambiguities[1]`). One card, not one per seller: the checkout carries a single delivery for the whole handover
content (D21).

**VIEW-5 — The banner and the list are mutually exclusive.** Collapsed, the card shows `Wybierz wygodną dostawę Allegro Delivery!`
with `Sprawdź` and the `POKAŻ WIĘCEJ METOD DOSTAW` control; open, it shows the rows and `POKAŻ MNIEJ METOD DOSTAW`, and the
banner is gone (`checkout.json` `checkout.delivery.banner`, `.moreMethodsControl`; D19 #3;
`prototypes/.storybook/stories/_ui.js:243,252`).

**VIEW-6 — The chosen delivery renders seven facts and a two-part price.** Method `Allegro Delivery`, point `Allegro One Box`
with `Żwirki i Wigury 11`, promise `dostawa jutro – kup do 17:50`, `54 m od adresu`, `Opis: Zielony automat przy parkingu płatnym`,
`Godziny otwarcia: całodobowo`, the action `Zmień punkt`, and the price as struck `10,49 zł` beside `SMART 0,00 zł`
(`checkout.json` `checkout.delivery.chosen.method`, `.pointName`, `.pointAddress`, `.promise`, `.distance`, `.pointDescription`,
`.openingHours`, `.changePointAction`, `.price`, `.smartPrice`). The charged `0,00 zł` is the chosen method's `price` and it replaces
the handover's `totals.delivery`; the delta is the difference the view reports (D16). The struck `10,49 zł` is the same entry's
configured `listPrice` (**D32**, element 04 RULE-2): the strike renders `listPrice` where the entry carries one, the charge always
renders `price`, and an entry without `listPrice` renders **no** strike — `SMART` is the badge, never a computed discount. The
capture strikes the One Box row only, so every other row renders its configured charged price alone (`COURIER` `14,99 zł` with no
strike, the fixture-only pair `0,00 zł`; element 04 RULE-2). The promise is the catalogue entry's configured text — static wording, never a computation and
never the handover's `deliveryEstimates`, which the customer never sees (element 04 RULE-6, `04-delivery-method.md:179-182`, its
Q-04-2, D26). Neither amount is measured from anything: the pair is read from the catalogue entry and from no other source, so
the view computes no price and no discount (D32, and Q-08-1 closes on the same reading).

**VIEW-7 — A method the policy excludes is shown, greyed, and its radio is disabled with the reason on the row.**
`AUTOMAT_PACZKOWY` (`Automat paczkowy`, one of element 04's fixture-only rows) at `Żwirki i Wigury 11` renders at its configured price with
the reason `nie mieści się w punkcie odbioru`, and cannot be chosen (D3, D4, D19 #1, #2); the verdict is element 09's fixture
entry for that code (its I9). The exclusion is the policy's decision on the basket content — "it will not work if you have wash
machine or refrigerator in the basket" (`SRT 79`). An excluded method is never removed from the list: the customer sees the
refusal on the row it applies to (`SRT 86`–`SRT 88`, the chosen method must be feasible for the content).

**VIEW-8 — With nothing chosen, the delivery block says so twice.** The card renders `nie wybrano metody dostawy` (D19 #12) and,
in the reason colour, `wybierz metodę dostawy` (D19 #10), and the primary action is disabled (VIEW-12). No state invents a default
method: the delivery is `null` until the customer picks one (D21;
`prototypes/.storybook/stories/checkout.stories.js:214,273`).

**VIEW-9 — The summary is three lines of arithmetic and one action.** `Wartość produktów` `162,92 zł`; `Dostawa` as struck
`10,49 zł` before the charged `0,00 zł`; `Razem` `162,92 zł` emphasised; `KUPUJĘ I PŁACĘ`
(`checkout.json` `checkout.summary.productValue`, `.delivery.before`, `.delivery.after`, `.total`, `.primaryAction.label`).
`Razem` = product value + charged delivery, and the charged delivery is the method's `price`, never its `listPrice` (D32;
`derivedChecks.arithmetic[0]`) — `162920 + 0 = 162920`. `Razem` is the amount the `PaymentConfirmation` must
confirm (D22) — the page shows no other total.

**VIEW-10 — The savings line exists only when the method carries a `listPrice`.** `oszczędzasz 10,49 zł` appears when the entry's
configured `listPrice` minus its charged `price` is positive, and is that subtraction (`10,49 − 0,00 = 10,49`), not a second
discount (D32; `checkout.json` `checkout.summary.savings`, `derivedChecks.arithmetic[1]`). An entry without `listPrice` renders
neither a strike nor a savings figure, so `COURIER` shows `14,99 zł` alone. Basket discounting is not repeated here (D5).

**VIEW-11 — Any moved `productValue` is announced on the shipment card, a rise warning and a drop informing.** The notice fires on
any `difference.productValue` other than `same` (**D33**) — the `direction` vocabulary of `08-checkout-repricing.md:34`, the pair's
shape at element 08 RULE-6, `08:205-206` — and its copy is chosen by that direction:

| `difference.productValue` | notice | unit-price pair |
|---|---|---|
| `dearer` | `Cena produktu wzrosła od momentu dodania do koszyka.` (D19 #7) | `97,93 zł → 104,93 zł`, delta `+7,00 zł` (D19 #8) |
| `cheaper` | `Cena produktu spadła od momentu dodania do koszyka.` | the same pair signed down, `104,93 zł → 97,93 zł`, delta `−7,00 zł` |
| `same` | no notice at all | — |

Fired, the shipment total, `Wartość produktów` and `Razem` all render the moved figure — `169,92 zł` on the rise above, `162,92 zł`
on the drop. The rise trio is D19 #7/#8's and not an RP row's: no RP row moves a product price up by more than a tenths digit, RP-8
is the only row that moves it up at all (`64990 → 64995`, `dearer 5` in the tenths unit = half a grosz, so no move reaches a whole
grosz), while RP-3, RP-4 and RP-5 move it **down** (`cheaper 1960` each,
`08:152-154`) — VIEW-11b, D19 #7, #8, basket D31, `index.md` §Capabilities,
`CheckoutRepricing`. A rise never changes silently, a drop is never silent either, and neither
holds a different copy: only the verb differs (**D33**). The prototype renders the rise state only
(`prototypes/.storybook/stories/checkout.stories.js:236-253`, whose summary at `:251` keeps the primary action enabled), which is why
the drop's copy is specified here and not in D19.

**VIEW-11b — The three amounts of VIEW-11 are D19 #8's, not material arithmetic.** `97,93` is `162,92 − 64,99`, where `162,92` is
`checkout.json` `checkout.summary.productValue` and `64,99` is the second basket line's price
(`docs/raw/materials/basket.json:55`; `docs/specs/basket/03-money.md:27`). D19 #8 therefore **overrides** `checkout.json`
`derivedChecks.ambiguities[0]`, which states that the two captures "cannot be chained by arithmetic" because the basket was
modified between them — the basket's own arithmetic is `99,89 + 64,99 = 164,88` (`basket.json:102`). The trio is normative
because D19 accepted it; it is not re-derivable from the materials and must never be cited as if it were.

**VIEW-11c — A change confined to delivery notifies under the same rule and names delivery (D33).** When `difference.productValue`
is `same` and `difference.delivery` is not, the notice moves to the `Dostawa` line of `Podsumowanie` and carries
`Cena dostawy wzrosła od momentu dodania do koszyka.` or `Cena dostawy spadła od momentu dodania do koszyka.` — the VIEW-11 rule and
its two directions, with the subject named. The delta the line shows is `difference.delivery` (RP-1's `dearer 500` = `+0,50 zł`,
RP-2's `cheaper 9990` = `−9,99 zł`), and `Razem` follows it; the shipment card, whose product value did not move, carries no notice
(RP-1 at `:150` is the row that proves the case). A `same` delivery renders no notice, and nothing here re-reads the catalogue: the
notices are rendered from element 08's three `difference` components, so a `stale` line, which moves nothing, is silent.

**VIEW-12 — A refused guard disables the action and lists one reason per offending section.** The summary renders the block
`Nie możemy złożyć zamówienia` with one line per offending section — `wybierz metodę dostawy — Dostawa`, `podaj numer telefonu —
Odbiorca przesyłki`, `uzupełnij NIP — Odbiorca przesyłki · faktura` — closed by `Zamówienie nie zostało złożone.` (D19 #9–#13).
The same facts repeat on the sections themselves (VIEW-3, VIEW-8), so the list never names a section that looks complete; the wire
names the same components as payload paths in element 10's `missing[]` (`recipient`, `recipient.phone`, `invoice.nip` — D37), and the
page renders them from the stored state rather than from the code. The delivery
price and `Razem` render `—`, because with no method chosen neither is determined (`prototypes/README.md` §Truth rules). The
action is the guarded one: it passes only when the chosen method is feasible for the content **and** the data is complete
(`SRT 86`–`SRT 91`; `index.md` §Capabilities, `CheckoutGuard`).

**VIEW-12b — A fulfilment failure turns the terminal action into a retry and shows the support reference (D34, D38).** When
fulfilment answers without accepting the order, the page says it in one non-technical sentence — `Nie udało się złożyć zamówienia.
Spróbuj ponownie.` — and adds the **support reference** `Numer zgłoszenia` carrying this checkout's `checkoutId` (`CO-3f7a91c4`,
D19 #15, element 03 §Instance B). No upstream code, no `missing[]`, no reason list reaches the page: the code is the operator's and
the id is what the customer quotes (element 02 VIEW-25). Two states follow, chosen by the kind of failure and never by the customer
(D38, element 12 §Answers):

| fulfilment's answer | this view renders | the terminal action |
|---|---|---|
| a `5xx`, a timeout, or a rejected credential — outcome **unknown** | the checkout is `confirmed`, so the page renders read-only from the frozen choice: the delivery and the recipient show, the two `PATCH` routes answer `422 CHECKOUT_NOT_OPEN` (element 11 §1) and the delivery list is not openable | `SPRÓBUJ PONOWNIE`, which re-sends the **identical** frozen order — `placedAt` and `orderHash` included — through element 11 §4 steps 6–7 |
| a definite `4xx` — `422 ORDER_INCOMPLETE`, `409 ORDER_HASH_CONFLICT`, any other `4xx` | the checkout is back in `open`, everything the customer entered is still stored and editable | `KUPUJĘ I PŁACĘ` is back as soon as the guard passes, and the next confirm composes a new order |

The sentence and the support reference are the same in both rows, and the reference is deliberately not element 02's
`Numer zamówienia`: it exists because no order does. Nothing here retries by itself (VIEW-25 closes the same state from the
confirmation side). No story renders VIEW-12b — the gallery's seven states carry neither failure branch (`prototypes/README.md`),
so the two strings are specified and not prototyped in this pass.

**VIEW-13 — Money is rendered, never stored as text.** PLN, two decimals, comma separator, non-breaking space before the code —
`162,92 zł` — from a `long amount` counting tenths of a grosz (`162920`, `10490`, `169920`) with `String currency`; one explicit
half-up rounding at the boundary and none in the view (basket D34; `docs/specs/basket/03-money.md:40` — RULE-5, and `:42` — RULE-7 for the rendering; `index.md` §Properties — PLN, two decimals, `pl-PL`).

**VIEW-14 — The recipient form is seven labelled fields and two actions, and the invoice branch is open inside it.** `Imię i
nazwisko`, `Ulica i numer`, `Kod pocztowy`, `Miasto`, `Telefon`, `NIP`, `Nazwa firmy`; `Chcę otrzymać fakturę` checked with `NIP`
and `Nazwa firmy` empty; `ZAPISZ` and `ANULUJ` (D19 #4–#6, D14, D12). `ZAPISZ` stores the recipient on the checkout-process and
returns to the card, `ANULUJ` returns without storing the edited values — the form is a gallery state that holds nothing, and no
decision defines a cancel (D14, D24 — the recipient survives a re-priced handover;
`prototypes/.storybook/stories/_ui.js:197-198`). Whether a field may be rejected and with which copy is in no material → Q-01-1.

**VIEW-15 — Two controls are rendering-only and must not be read as behaviour.** `Rozwiń szczegóły zakupu` and `DODAJ` beside
`Uwagi do zakupu (opcjonalnie)` render and do nothing: no state opens the shipment detail, and the notes field's open state is
not one of the seven (`prototypes/README.md` deviation 3; `checkout.json` `checkout.delivery.purchaseNotes`). Whether a purchase
note is part of the order at all is not decided by any material → Q-01-2.

**VIEW-16 — The view computes no date and no availability.** The promise under the delivery method is the catalogue entry's
configured text (element 04 RULE-6, `04-delivery-method.md:179-182`, D26), never the handover's `deliveryEstimates` — those answers
is the range the customer is owed and the customer never sees it; the view reads no catalogue availability and shows no stock state —
the basket already refused what could not be bought (`docs/specs/basket/log.md:103`, basket D33).

## Absent by decision

- **No `Płatność` section, no payment method list, no method activation** — D2 removed payment, D17 removed the section, so
  `checkout.json` `checkout.payment` (`deferredGroup`, `standardGroup`, `separator`) stays a transcription fact only.
- **No discount block and no Smart! Monety card** — D5: discounting is the basket's, and `checkout.json` `checkout.discounts`
  (`heading`, `codeInput`, `yourDiscounts`) is never rendered.
- **No `Twój Smart! wygasa` / `smartOffer` card** — it sells a subscription rather than describing the checkout state; the `SMART`
  badge on the delivery price keeps the price fact complete (`prototypes/README.md` §Scope note; `checkout.json`
  `checkout.smartOffer`).
- **No discount entry, no coupon field, no gift card** — D5, and `checkout.json` `notPresent` records the capture's own gap.
- **No step indicator, no progress bar, no site menu, no login state** — `checkout.json` `pageFurniture.noSession`.

## Failure and degraded states

| state | what the view does | citation |
|---|---|---|
| the handover re-priced by a newer `revision` | totals and the notice of VIEW-11; the recipient is kept and the delivery choice is re-validated, cleared when the new content makes it infeasible, which lands on VIEW-8 and VIEW-12 | D24, D16, basket D32 (one checkout per basket, keyed by `basketId` — `03-checkout-process.md:13`), D25 (no `superseded` state, `CheckoutService.java:52-66`) |
| the guard refuses | action disabled, one reason per section, `Razem` `—`, no order exists | VIEW-12, `SRT 86`–`SRT 91` |
| the offer price cannot be re-read | the line is `stale` or `unavailable`, so `blocked` is true and the guarded action refuses: the action is disabled and the reason names the summary block, as VIEW-12 does | `08-checkout-repricing.md:36` (`blocked` is `true` when a line is `unavailable` or `stale`), `08-checkout-repricing.md:190-202` (RULE-3, RULE-4 — the line still answers `same 0`, and the confirm refuses `OFFER_DETAILS_MISSING`), `index.md` §Properties (guard, re-pricing and payment confirmation must all pass), `SRT 91` "it is important that we validate everything" |
| the handover re-priced so that only the delivery moved | the notice of VIEW-11c on the `Dostawa` line, the shipment card untouched, `Razem` following | D33, `08:150` (RP-1) |
| the payment confirmation refuses or does not match the total | the action is refused and no order is composed; the view states it on the summary block, the customer's payment method is never asked for | D15, D22 |
| fulfilment answers `422 ORDER_INCOMPLETE` | fulfilment accepted nothing, so no order exists there; the checkout **returns to `open`** (D38) and the page stays this view, never the confirmation, with everything the customer entered still stored | element 02 VIEW-25, element 03 RULE-13, `docs/specs/fulfillment/12-order-handover.md:38-41` |
| fulfilment answers `5xx` or times out, or our credential is rejected | the checkout stays `confirmed`: the page renders read-only, carries the message and `Numer zgłoszenia`, and `SPRÓBUJ PONOWNIE` re-sends the identical frozen order | VIEW-12b, D34, D38, element 12 §Answers, element 02 VIEW-25 |
| a definite `4xx` other than `422 ORDER_INCOMPLETE` — `409 ORDER_HASH_CONFLICT`, `REQUEST_REJECTED` | the checkout **returns to `open`**, the frozen order is discarded, the message and the support reference stay, and the customer repairs the data | VIEW-12b, element 03 RULE-13, element 12 §Answers |

The refused-action copy for the two degraded rows that no material names is Q-01-3. No state of this view retries anything by
itself: `SPRÓBUJ PONOWNIE` is a click like any other, and the customer's click is the only trigger (`SRT 85`).

## Open questions

| id | question | recommendation |
|---|---|---|
| Q-01-1 | the recipient form renders no per-field validation state; may a field be rejected on `ZAPISZ`, and with which copy? | refuse only what the guard needs (name, street, postal code, city, phone), state the reason on the field, keep the four D19 #4–#6 labels unchanged until an element 05 rule fixes the copy |
| Q-01-2 | is `Uwagi do zakupu` part of the order at all? `checkout.json` `checkout.delivery.purchaseNotes` transcribes the row with its `DODAJ`, and no decision names such a note in the `Order` (`index.md` §Capabilities, `OrderComposition`) | keep the row rendering-only, as prototyped (VIEW-15), until element 06 decides whether the `Order` carries a note |
| Q-01-3 | the price-read and payment-confirmation refusals have no accepted copy — D19 numbered only the three guard reasons | reuse VIEW-12's shape with one reason on the `Podsumowanie` section, wording fixed together with element 08 and element 07 |
| Q-01-4 (**answered — D33**) | VIEW-11's notice was specified for a `dearer` **product** price only. Element 08 answers `cheaper` and `same` too (`08-checkout-repricing.md:34`), and a `dearer` on `delivery` with `productValue` `same 0` (RP-1, `08:150`) had no copy either | **D33: the notice fires on any `productValue` difference, in two copies** — `Cena produktu wzrosła od momentu dodania do koszyka.` (a rise, D19 #7) and `Cena produktu spadła od momentu dodania do koszyka.` (a drop, the parallel string) — **and a change confined to delivery notifies under the same rule, naming delivery**: `Cena dostawy …` on the `Dostawa` line, with `difference.delivery` as its delta (VIEW-11, VIEW-11c). `same` still renders no notice |

Not open: `Płatność` placement (D17), discount placement (D5), one delivery per checkout (D21), payment as a confirmation rather
than a choice (D15), the recipient surviving a re-priced handover (D24), and the absence of a `superseded` state (D25). Closed since:
what the struck delivery price is measured from (D32 — the catalogue entry's `listPrice`), and which price movements carry a notice
(D33 — any `productValue` difference, plus a delivery-only one, VIEW-11/VIEW-11c).
