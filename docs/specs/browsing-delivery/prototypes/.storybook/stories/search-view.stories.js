// Element 02 — Search view. One export per meaningful state; the ids are fixed by
// `prototypes/.storybook/flows.json`, so each story carries an explicit `__id`.
//
// Every string, count and price comes from `docs/raw/Iphone Charger w Elektronika - oferty Allegro.png`
// read 2026-12-03 unless the note says `(assumption)`. No fetching, no state, no business logic: the
// renderer owns nothing, each story owns its data.
import { STORIES, esc, mount, plainLink, breadcrumb, facetGroup, resultRow, page } from './_ui.js';

const HEADER = {
  query: 'iPhone charger',
  scope: 'Elektronika',
  submit: 'SZUKAJ',
  submitId: 'open-catalog',
  submitGo: STORIES.catalog,
  icons: [
    { label: 'dostawa' },
    { label: 'obserwowane' },
    { label: 'wiadomości', badge: '2' },
    { label: 'powiadomienia', badge: '1' },
    { label: 'koszyk', badge: '6' },
  ],
};

const CRUMBS = [
  { label: 'Allegro' },
  { label: 'Elektronika' },
  { label: 'Akcesoria GSM', current: false, assumption: true },
];

const SUB = [
  ['Telefony i Akcesoria', 1945],
  ['RTV i AGD', 47],
  ['Komputery', 8],
  ['Fotografia', 1],
];

// Facet order and counts as the capture shows them; the prices in the Cena group are the capture's bucketing,
// not a computed range (element 05 owns which facets exist, element 02 only renders them).
const FACETS = [
  {
    title: 'Filtry',
    kind: 'chip',
    caption: 'Filtry z kategorii Akcesoria GSM - Ładowarki',
    items: [
      { label: 'dostawa przed mikołajkami', on: true },
      { label: 'Allegro Smart!' },
      { label: 'nowe' },
      { label: 'kup teraz' },
      { label: 'dostawa do jutra' },
    ],
  },
  {
    title: 'Darmowa dostawa i zwrot',
    items: [{ label: 'Allegro Smart!' }, { label: 'darmowa dostawa' }, { label: 'darmowy zwrot' }],
  },
  {
    title: 'Czas dostawy',
    kind: 'radio',
    items: [
      { label: 'dostawa dzisiaj', group: 'czas' },
      { label: 'dostawa do jutra', group: 'czas' },
      { label: 'dostawa przed mikołajkami', group: 'czas' },
      { label: 'dostawa do poniedziałku', group: 'czas' },
    ],
  },
  {
    title: 'Stan',
    items: [
      { label: 'nowe', count: '1916' },
      { label: 'jak nowe', count: '61' },
      { label: 'używane', count: '19' },
      { label: 'uszkodzone', count: '4' },
      { label: 'odnowione', count: '0', disabled: true },
      { label: 'produkty cyfrowe', count: '0', disabled: true },
    ],
  },
  {
    title: 'Miejsce wysyłki',
    items: [
      { label: 'wysyłka z Polski', count: '1931' },
      { label: 'wysyłka z Czech', count: '31' },
      { label: 'wysyłka ze Słowacji', count: '10' },
      { label: 'wysyłka z Węgier', count: '3' },
      { label: 'wysyłka z Chin', count: '5' },
      { label: 'wysyłka z pozostałych krajów UE', count: '18' },
      { label: 'wysyłka z Magazynu Allegro', count: '10' },
    ],
  },
  {
    title: 'Rodzaj oferty',
    items: [
      { label: 'kup teraz', count: '2000' },
      { label: 'licytacje', count: '0', disabled: true },
    ],
  },
  {
    title: 'Cena (zł)',
    kind: 'radio',
    price: true,
    items: [
      { label: 'poniżej 25 zł', count: '95', group: 'cena' },
      { label: '25 zł do 50 zł', count: '353', group: 'cena' },
      { label: '50 zł do 75 zł', count: '214', group: 'cena' },
      { label: '75 zł do 100 zł', count: '137', group: 'cena' },
      { label: 'powyżej 100 zł', count: '432', group: 'cena' },
    ],
  },
  {
    title: 'Strefa Okazji',
    items: [
      { label: 'wszystkie okazje i promocje' },
      { label: 'Oferty na święta' },
      { label: 'Tylko w Smart!' },
      { label: 'sezonowe oferty i rabaty' },
    ],
  },
  { title: 'Płatności', items: [{ label: 'raty zero' }] },
  {
    title: 'Sposoby dostawy',
    more: 'WIĘCEJ (7)',
    items: [
      { label: 'Allegro One Box' },
      { label: 'Allegro One Punkt' },
      { label: 'Kurier' },
      { label: 'Allegro XL' },
      { label: 'Allegro MiniPrzesyłka' },
    ],
  },
  {
    title: 'Dostawa za granicę',
    more: 'WIĘCEJ (20)',
    items: [{ label: 'Ukraina', disabled: true }, { label: 'Czechy' }, { label: 'Węgry' }, { label: 'Słowacja' }],
  },
  { title: 'Lokalizacja', collapsed: true },
  { title: 'Ocena produktu', collapsed: true },
];

const ROWS = [
  {
    offerId: 'open-offer-1',
    title: 'Ładowarka sieciowa DDOO 25W USB-C do Apple z kablem 1,5 m',
    rating: '4,72',
    reviews: '166',
    bought: '307 osób',
    attributes: [
      ['Kolor', 'biały'],
      ['Liczba urządzeń ładowanych jednocześnie', '1'],
      ['Długość przewodu', '1,5 m'],
    ],
    variants: true,
    offers: '2 oferty',
    price: { price: '59,00 zł', delivery: '69,49 zł z dostawą' },
    payLater: true,
    eta: 'przed mikołajkami (jutro) – kup do 15:30',
    sellerType: 'Firma',
    sponsored: true,
    cta: { id: 'add-ddoo', label: 'Dodaj do koszyka' },
  },
  {
    offerId: 'open-offer-2',
    title: 'Ładowarka sieciowa ARSA GO 2xUSB 20W Quick Charge 3.0 biały',
    rating: '4,72',
    reviews: '1064',
    bought: '217 osób',
    attributes: [
      ['Kolor', 'biały'],
      ['Liczba urządzeń ładowanych jednocześnie', '3'],
      ['Długość przewodu', '1,2 m'],
    ],
    price: { price: '45,00 zł', delivery: '52,99 zł z dostawą' },
    payLater: true,
    eta: 'przed mikołajkami (jutro) – kup do 14:00',
    sellerType: 'Firma',
    sponsored: true,
    cta: { id: 'add-arsa', label: 'Dodaj do koszyka' },
  },
  {
    offerId: 'open-offer-3',
    title: 'Ładowarka sieciowa Lewer do Apple z przewodem 1 m USB-C/Lightning biały',
    rating: '3,06',
    reviews: '28',
    bought: '168 osób',
    attributes: [
      ['Kolor', 'biały'],
      ['Długość przewodu', '1 m'],
    ],
    price: { price: '47,40 zł', struck: '49,90 zł', discount: '-5%', delivery: '57,89 zł z dostawą' },
    payLater: true,
    eta: 'przed mikołajkami (jutro) – kup do 18:30',
    sellerType: 'Oficjalny sklep',
    sponsored: true,
    cta: { id: 'add-lewer', label: 'Dodaj do koszyka' },
  },
  {
    offerId: 'open-offer-4',
    title: 'Ładowarka sieciowa Hello Case do Apple 3000 mA 1 m USB typ C',
    rating: '4,70',
    reviews: '1573',
    bought: '556 osób',
    attributes: [
      ['Kolor', 'biały'],
      ['Liczba urządzeń ładowanych jednocześnie', '2'],
      ['Długość przewodu', '1 m'],
    ],
    variants: true,
    offers: '3 oferty',
    price: { price: '32,99 zł', delivery: '42,98 zł z dostawą' },
    payLater: true,
    eta: 'przed mikołajkami (jutro) – kup do 16:30',
    sellerType: 'Firma',
    cta: { id: 'add-hello', label: 'Dodaj do koszyka' },
  },
];

const subcategories = (items) => `
  <nav class="card">
    <h3>Podkategorie</h3>
    <p class="cap">${plainLink('cofnij do Allegro')}</p>
    <ul class="subcats">${items
      .map(([label, n]) => `<li>${plainLink(label)} <span class="cap">(${esc(n)})</span></li>`)
      .join('')}</ul>
  </nav>`;

const facets = (items) => `<div class="facets">${items.map(facetGroup).join('')}</div>`;

const toolbar = ({ sort, page: pager, count }) => `
  <div class="toolbar card">
    <span class="cap">${esc(count)}</span>
    <span class="sort">sortowanie <b>${esc(sort)}</b> ▾</span>
    <span class="pager">${pager}</span>
  </div>`;

const emptyState = () => `
  <div class="card empty">
    <h2>Brak ofert spełniających wybrane filtry</h2>
    <p class="cap">The knowledge base treats a filter combination with no results as an error state under that URL,
    never as an empty list (<b>listing-and-facets.md:19</b>, <b>:158</b>). The UI counterpart is this message plus a way back —
    both, not one.</p>
    <p>${plainLink('Wyczyść filtry')} · ${plainLink('Wróć do katalogu')}</p>
  </div>`;

const render = (args) =>
  mount(
    document.createElement('div'),
    page({
      header: HEADER,
      layout: 'split',
      head: `${breadcrumb(CRUMBS)}
        <div class="head">
          <h1>szukasz „${esc(args.query)}”</h1>
          <span class="sub">(${esc(args.count)})</span>
          <span class="aside">♡ ${plainLink('Polub wyszukiwanie')}</span>
        </div>`,
      body: `<div class="left-col">${subcategories(SUB)}${facets(FACETS)}</div>`,
      currentStory: args.currentStory,
      note: args.note,
    }),
  );

// The split layout is two columns: facets left, results right. `page()` renders one body, so the results column
// travels inside the same body block and the grid places both through `.facets` + `.results`.
const withResults = (args) => {
  const canvas = render(args);
  const main = canvas.querySelector('main');
  const results = document.createElement('section');
  results.className = 'results';
  results.style.minWidth = '0';
  results.innerHTML = [toolbar(args.toolbar), args.empty ? emptyState() : args.rows.map(resultRow).join('')].join('');
  main.insertBefore(results, main.querySelector('.note'));
  return canvas;
};

export default { title: 'Search view', render: withResults };

const NOTE =
  'register: docs/raw/Iphone Charger w Elektronika … .png · element 05 owns which facets exist and their counts; this view only renders them · the result count, the sort label and the pager are the capture’s';

export const Default = {
  name: 'Default',
  parameters: { __id: 'search-view--default' },
  args: {
    query: 'iPhone charger',
    count: '2 000 ofert',
    rows: ROWS,
    toolbar: { sort: 'trafność: największa', page: '1 z 34', count: '2 000 ofert' },
    currentStory: STORIES.search,
    note: `${NOTE} · every row carries an offer link (\`#open-offer\`) to the detail view — element 03`,
  },
};

export const Empty = {
  name: 'Empty',
  parameters: { __id: 'search-view--empty' },
  args: {
    query: 'iPhone charger',
    count: '0 ofert',
    rows: [],
    empty: true,
    toolbar: { sort: 'trafność: największa', page: '1 z 1', count: '0 ofert' },
    currentStory: STORIES.searchEmpty,
    note: `${NOTE} · no capture shows a zero-result page, so the wording is (assumption); the rule that it must exist is published`,
  },
};

export const Filtered = {
  name: 'Filtered',
  parameters: { __id: 'search-view--filtered' },
  args: {
    query: 'iPhone charger',
    count: '353 oferty',
    rows: ROWS.slice(0, 2),
    toolbar: { sort: 'trafność: największa', page: '1 z 6', count: '353 oferty' },
    currentStory: STORIES.searchFiltered,
    note: `${NOTE} · two facets applied (cena 25–50 zł, wysyłka z Polski): the count drops and the pager stops at 1 — the arithmetic of which offers survive is (assumption), the capture only shows the unfiltered set`,
  },
};
