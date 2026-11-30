// Elements 01 and 02 — `Dostawa i płatność` and the order confirmation. One export per meaningful state; the seven
// ids are fixed by `prototypes/.storybook/flows.json` and the spec board, so each story carries an explicit `__id`
// (Storybook's default id would be derived from the shared meta title).
//
// Provenance: every label, figure and address that the materials carry comes from `docs/raw/materials/checkout.json`
// (the transcription of `docs/raw/checkout.png`); every value the materials do not carry is specified — numbered and
// enumerated — in `docs/specs/checkout/log.md` under D19, which accepted them as normative and removed the markers.
// That list, not this file, is the authority for `Kurier`, `Punkt odbioru`, the refusal text, the form labels, the
// reasons, the duplicate notice and the rest of the twenty values. The confirmation's identity is D31's, not D19's.
//
// No fetching, no state, no business logic. The page carries recipient, shipment, delivery, summary and the primary
// action only (D17): the capture's payment block and discount block are out of this increment and no screen renders them.
import {
  STORIES,
  esc,
  pln,
  mount,
  button,
  recipientCard,
  recipientForm,
  shipmentCard,
  summary,
  page,
} from './_ui.js';

const RECIPIENT = {
  heading: 'Odbiorca przesyłki',
  name: 'Michał Michaluk',
  addressLines: ['Żwirki i Wigury 7/9', '54-621 Wrocław', 'Polska'],
  phone: '+48504773082',
  change: 'ZMIEŃ ADRES',
  invoice: {
    question: 'Potrzebujesz faktury do zamówienia?',
    label: 'Chcę otrzymać fakturę',
    helper:
      'Jeżeli w tym kroku nie podasz NIP-u i innych danych firmowych, możesz nie otrzymać faktury za ten zakup.',
    checked: false,
  },
  fields: {
    name: 'Imię i nazwisko',
    street: 'Ulica i numer',
    postalCode: 'Kod pocztowy',
    city: 'Miasto',
    phone: 'Telefon',
    nip: 'NIP',
    company: 'Nazwa firmy',
  },
  save: 'ZAPISZ',
  cancel: 'ANULUJ',
};

const PRICE = { before: 10.49, after: 0 };

// Only the two states that no control of the page itself reaches are switched from the prototype strip.
const PROTO_VIEW1 = [
  ['price changed', STORIES.priceChanged, 'proto-price'],
  ['blocked', STORIES.blocked, 'proto-blocked'],
];
const PROTO_FROM_PRICE = [['blocked', STORIES.blocked, 'proto-blocked']];

// Element 01 — the open method list: one row per element 04 catalogue entry, labelled with the catalogue's `name` and
// carrying only its own detail, promise and price. The struck list price and the SMART badge belong to the One Box row.
const METHODS = [
  {
    id: 'method-onebox',
    name: 'Allegro Delivery',
    method: 'Allegro One Box',
    detail: 'Żwirki i Wigury 11 · 54 m od adresu',
    promise: 'dostawa jutro – kup do 17:50',
    price: PRICE,
    chosen: true,
    go: STORIES.default,
  },
  {
    id: 'method-courier',
    name: 'Kurier',
    detail: 'na adres: Żwirki i Wigury 7/9',
    promise: 'dostawa 1–2 dni robocze',
    price: { after: 14.99 },
  },
  {
    id: 'method-point',
    name: 'Punkt odbioru',
    detail: 'Żwirki i Wigury 9 · 120 m od adresu',
    promise: 'dostawa jutro – kup do 17:50',
    price: { after: 0 },
  },
  {
    id: 'method-locker',
    name: 'Automat paczkowy',
    detail: 'Żwirki i Wigury 11',
    promise: 'dostawa jutro – kup do 17:50',
    price: { after: 0 },
    disabled: true,
    reason: 'nie mieści się w punkcie odbioru',
  },
];

const SHIPMENT = {
  label: 'Przesyłka 1 z 1',
  itemCount: '2 produkty',
  seller: 'UGREEN POLSKA',
  sellerKind: 'Firma',
  total: 162.92,
  thumbnails: 2,
  expand: 'Rozwiń szczegóły zakupu',
  banner: 'Wybierz wygodną dostawę Allegro Delivery!',
  bannerAction: 'Sprawdź',
  heading: 'Dostawa',
  chosen: {
    method: 'Allegro Delivery',
    pointName: 'Allegro One Box',
    pointAddress: 'Żwirki i Wigury 11',
    promise: 'dostawa jutro – kup do 17:50',
    distance: '54 m od adresu',
    description: 'Opis: Zielony automat przy parkingu płatnym',
    hours: 'Godziny otwarcia: całodobowo',
    change: 'Zmień punkt',
    price: PRICE,
  },
  more: 'POKAŻ WIĘCEJ METOD DOSTAW',
  fewer: 'POKAŻ MNIEJ METOD DOSTAW',
  none: 'nie wybrano metody dostawy',
  noneReason: 'wybierz metodę dostawy',
  notes: { label: 'Uwagi do zakupu (opcjonalnie)', action: 'DODAJ' },
};

const SUMMARY = {
  heading: 'Podsumowanie',
  productValueLabel: 'Wartość produktów',
  deliveryLabel: 'Dostawa',
  totalLabel: 'Razem',
  savingsLabel: 'oszczędzasz',
  productValue: 162.92,
  delivery: { before: 10.49, after: 0 },
  total: 162.92,
  savings: 10.49,
  primary: { label: 'KUPUJĘ I PŁACĘ' },
};

const ORDER = {
  heading: 'Dziękujemy, zamówienie zostało złożone',
  reference: 'CO-8b2e4f10',
  processingId: 'OP-2026-0003',
  state: 'pending',
  delivery: 'Allegro Delivery · Allegro One Box · Żwirki i Wigury 11 · dostawa jutro – kup do 17:50',
  recipient: 'Michał Michaluk · Żwirki i Wigury 7/9 · 54-621 Wrocław · Polska',
  paid: 162.92,
  next: [
    'Zamówienie trafiło do realizacji w magazynie.',
    'Powiadomimy Cię, gdy paczka będzie gotowa do odbioru.',
    'Nie możesz już dodać produktów — złożone zamówienie jest niezmienne.',
  ],
};

const doneBody = (d) => `
  <h1 class="page-title">${esc(d.heading)}</h1>
  ${d.notice ? `<div class="notice done"><b>${esc(d.notice)}</b></div>` : ''}
  <section class="card">
    <h2>Zamówienie</h2>
    <dl class="kv">
      <dt>Numer zamówienia</dt><dd>${esc(d.reference)}</dd>
      <dt>Realizacja</dt><dd>${esc(d.processingId)} · stan <b>${esc(d.state)}</b></dd>
      <dt>Dostawa</dt><dd>${esc(d.delivery)}</dd>
      <dt>Odbiorca</dt><dd>${esc(d.recipient)}</dd>
      <dt>Zapłacono</dt><dd><b>${pln(d.paid)}</b></dd>
    </dl>
  </section>
  <section class="card">
    <h2>Co dalej</h2>
    <ol class="next">${d.next.map((n) => `<li>${esc(n)}</li>`).join('')}</ol>
    ${d.back ? `<div class="actions">${button({ id: 'back', label: d.back, tone: 'ghost', go: STORIES.placed })}</div>` : ''}
  </section>`;

const body = (a) =>
  a.order
    ? doneBody(a.order)
    : `<div class="col">${a.form ? recipientForm(a.recipient) : recipientCard(a.recipient)}${shipmentCard(a.shipment)}</div>${summary(
        a.summary,
      )}`;

const render = (args) =>
  mount(
    document.createElement('div'),
    page({ body: body(args), title: args.title, layout: args.order ? 'single' : 'two', proto: args.proto }),
  );

export default { title: 'Checkout', render };

const TITLE = 'Dostawa i płatność';

// The reference state: every label and figure of `checkout.json`'s `checkout` block, minus the blocks D17 removed.
export const Default = {
  name: 'Default',
  parameters: { __id: 'checkout-default--default' },
  args: {
    title: TITLE,
    proto: PROTO_VIEW1,
    recipient: RECIPIENT,
    shipment: SHIPMENT,
    summary: SUMMARY,
  },
};

// D3 + D4: a configured method list with one refused method. The chosen row returns to the state it renders.
// Invented values: D19 #1–#3.
export const DeliveryOptions = {
  name: 'Delivery options — default',
  parameters: { __id: 'checkout-delivery-options--default' },
  args: {
    title: TITLE,
    proto: PROTO_VIEW1,
    recipient: RECIPIENT,
    shipment: { ...SHIPMENT, chosen: null, methods: METHODS },
    summary: SUMMARY,
  },
};

// D14 + D12: the recipient card as a form, with the invoice branch open and no NIP captured yet.
// Invented values: D19 #4–#6.
export const RecipientEdit = {
  name: 'Recipient edit — default',
  parameters: { __id: 'checkout-recipient-edit--default' },
  args: {
    title: TITLE,
    proto: PROTO_VIEW1,
    form: true,
    recipient: RECIPIENT,
    shipment: SHIPMENT,
    summary: SUMMARY,
  },
};

// Basket D31 + CheckoutRepricing: one unit price rose after the line entered the basket.
// 97,93 = 162,92 − 64,99 (both materials), so the new price 104,93 gives the total 169,92. Invented values: D19 #7–#8.
export const PriceChanged = {
  name: 'Price changed — default',
  parameters: { __id: 'checkout-price-changed--default' },
  args: {
    title: TITLE,
    proto: PROTO_FROM_PRICE,
    recipient: RECIPIENT,
    shipment: {
      ...SHIPMENT,
      total: 169.92,
      notice: {
        text: 'Cena produktu wzrosła od momentu dodania do koszyka.',
        detail: `<span class="struck">${pln(97.93)}</span> → <b>${pln(104.93)}</b> za sztukę · <b>+${pln(7)}</b>`,
      },
    },
    summary: { ...SUMMARY, productValue: 169.92, total: 169.92 },
  },
};

// The guarded action (index.md §Properties, seg 86–91): refused, so no order exists and no total is shown.
// Invented values: D19 #9–#13.
export const Blocked = {
  name: 'Blocked — default',
  parameters: { __id: 'checkout-blocked--default' },
  args: {
    title: TITLE,
    proto: [],
    recipient: {
      ...RECIPIENT,
      phone: null,
      phoneMissing: 'brak numeru telefonu',
      phoneReason: 'podaj numer telefonu',
      invoice: { ...RECIPIENT.invoice, checked: true, nipMissing: 'brak NIP-u i nazwy firmy', nipReason: 'uzupełnij NIP' },
    },
    shipment: { ...SHIPMENT, chosen: null },
    summary: {
      ...SUMMARY,
      delivery: null,
      total: null,
      savings: null,
      primary: { label: 'KUPUJĘ I PŁACĘ', disabled: true },
      reasons: {
        heading: 'Nie możemy złożyć zamówienia',
        items: [
          { reason: 'wybierz metodę dostawy', section: 'Dostawa' },
          { reason: 'podaj numer telefonu', section: 'Odbiorca przesyłki' },
          { reason: 'uzupełnij NIP', section: 'Odbiorca przesyłki · faktura' },
        ],
        footer: 'Zamówienie nie zostało złożone.',
      },
    },
  },
};

// D13 (201 processingId + state pending), D15 (fake payment confirmation), fulfilment 12 RULE-4 (pending first).
// Invented values: D19 #14, #17–#18; the identity is D31's, which supersedes D19 #15/#16 for this screen.
export const Placed = {
  name: 'Order placed — default',
  parameters: { __id: 'checkout-placed--default' },
  args: {
    proto: [['duplicate confirm', STORIES.duplicate, 'proto-duplicate']],
    order: ORDER,
  },
};

// Fulfilment 12 RULE-2 + D13 (200 duplicate): the repeated confirm is a no-op, so the page is the same order.
// Invented values: D19 #19–#20.
export const Duplicate = {
  name: 'Duplicate confirm — default',
  parameters: { __id: 'checkout-duplicate--default' },
  args: {
    proto: [],
    order: {
      ...ORDER,
      notice: 'Zamówienie zostało już złożone. Nie utworzyliśmy drugiego zamówienia.',
      back: 'WRÓĆ DO ZAMÓWIENIA',
    },
  },
};
