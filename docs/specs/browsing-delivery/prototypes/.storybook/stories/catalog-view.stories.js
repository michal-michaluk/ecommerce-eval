// Element 01 — Catalog view. One export per meaningful state; the ids are fixed by
// `prototypes/.storybook/flows.json` and the spec board, so each story carries an explicit `__id`
// (Storybook's default id would be derived from the shared meta title).
//
// Every string and number comes from `docs/raw/Elektronika - Allegro - Sklep AGD, RTV, komputery, laptopy,
// telefony.png` read 2026-12-03 unless the note says `(assumption)`.
// No fetching, no state, no business logic: the renderer owns nothing, each story owns its data.
import { STORIES, esc, mount, link, plainLink, carousel, categoryTiles, page } from './_ui.js';

const HEADER = {
  placeholder: 'czego szukasz?',
  scope: 'Elektronika',
  submit: 'SZUKAJ',
  submitId: 'open-search',
  submitGo: STORIES.search,
  icons: [
    { label: 'dostawa' },
    { label: 'obserwowane' },
    { label: 'wiadomości', badge: '2' },
    { label: 'powiadomienia', badge: '1' },
    { label: 'koszyk', badge: '6' },
  ],
};

const CATEGORIES = [
  'Komputery',
  'Telefony i akcesoria',
  'AGD drobne',
  'AGD wolnostojące',
  'Konsole do gier',
  'Laptopy',
  'Telewizory',
  'Drukarki i skanery',
  'Fotografia',
  'Sprzęt estradowy, studyjny',
];

const BANNER = {
  eyebrow: 'Sponsorowane',
  headline: 'Dodaj kartę Visa do Portfela Google i płać bezpieczniej w internecie.',
  footnote: 'Bezpieczniej w porównaniu z płatnościami fizyczną kartą Visa. Więcej informacji na visa.pl',
  action: 'SPRAWDŹ',
  marks: ['VISA', 'G Pay'],
};

const FOR_YOU = [
  { offerId: 'open-offer', price: '104,59 zł', title: 'WKŁAD FILTR WODY BRITA MAXTRA PURE…', eta: 'przed mikołajkami (jutro)' },
  { price: '289,00 zł', title: 'Ostrza wymienne do golarki Philips…', eta: 'przed mikołajkami (jutro) – kup do 13:00' },
  { price: '99,90 zł', title: 'DUŁOPIS 3D ZESTAW DLA DZIECI DRUKAR…', eta: 'przed mikołajkami (jutro) – kup do 19:40' },
  { price: '119,90 zł', title: 'APARAT CYFROWY DLA DZIECI…', eta: 'przed mikołajkami (jutro) – kup do 15:00' },
  {
    price: '55,17 zł',
    title: 'Filtr Do Ekspresu Delonghi Eletta…',
    discount: '-5%',
    struck: '58,60 zł',
    eta: 'przed mikołajkami (jutro) – kup do 15:15',
  },
  { price: '14,90 zł', title: 'SZABLONY DO DUŁOPISU 3D…', eta: 'przed mikołajkami (jutro) – kup do 15:00' },
];

const DEALS = [
  { price: '114,14 zł', title: 'WIDEOREJESTRATOR SAMOCHODOWY…', discount: '52%', struck: '237,80 zł', eta: 'przed mikołajkami (jutro) – kup do 14:00' },
  { price: '389,98 zł', title: 'Ekspres do kawy Yoyer Cieśnieniowy Kolbowy…', discount: '44%', struck: '700,00 zł', eta: 'dostawa śr. 9 gru.' },
  { price: '799,00 zł', title: 'Pralka VivaX WFL-120716DSi 7kg…', discount: '11%', struck: '899,00 zł', eta: 'dostawa w poniedziałek' },
  { price: '479,00 zł', title: 'Telewizor Kruger&Matz 32" HD DVB-T2 H.26…', discount: '9%', struck: '529,00 zł', eta: 'przed mikołajkami (jutro)' },
];

const SMART_DEALS = [
  { price: '90,00 zł', title: 'Pendrive do iPhone 15 iPad SANDISK Dual…', struck: '98,89 zł', tags: [{ label: 'Tylko w Smart!' }], eta: 'przed mikołajkami (jutro) – kup do 13:00' },
  { price: '70,10 zł', title: 'ORYGINALNA ŁADOWARKA…', struck: '73,79 zł', tags: [{ label: 'Tylko w Smart!' }], eta: 'przed mikołajkami (jutro) – kup do 15:00' },
  { price: '991,18 zł', title: 'Głośnik domowy Marshall Acton III…', struck: '1 043,35 zł', tags: [{ label: 'Tylko w Smart!' }], eta: 'przed mikołajkami (jutro) – kup do 23:59' },
  { price: '1 234,05 zł', title: 'REJESTRATOR TRASY LUSTERKO MIO MIWU…', struck: '1 289,00 zł', tags: [{ label: 'Tylko w Smart!' }], eta: 'przed mikołajkami (jutro)' },
];

// This row carries neither the PAY line nor a delivery sentence in the capture — rendered as captured.
const MAYBE = [
  { price: '473,90 zł', title: 'Czytnik Berni Cognita Tab8 7,8" 16GB wifi B…', pay: false },
  { price: '49,90 zł', title: 'BASEUS SZYBKA ŁADOWARKA…', pay: false },
  { price: '1139,00 zł', title: 'Kamera termowizyjna AUTOSNAP P3PRO…', pay: false },
  { price: '999,00 zł', title: 'ZMYWARKA WOLNOSTOJĄCA…', pay: false },
];

const RANKINGS = [
  {
    title: 'Ranking smartfonów',
    links: ['Ranking mikrofonów do 150 zł', 'Ranking tabletów graficznych do 200 zł', 'Ranking fotosiażek', 'Ranking mikrofonów do 400 zł', 'Ranking smartfonów do 200 zł'],
  },
  {
    title: 'Ranking ekspresów do kawy',
    links: ['Ranking klawiatur do 100 zł', 'Ranking klawiatur do 150 zł', 'Ranking klawiatur do 200 zł', 'Ranking klawiatur do 250 zł', 'Ranking klawiatur do 400 zł'],
  },
  {
    title: 'Ranking odkurzaczy',
    links: ['Najlepsze czajniki elektryczne do 100 zł ranking', 'Najlepsze butle i napoje do saturatorów ranking', 'Najlepsze czajniki elektryczne do 50 zł ranking', 'Najlepsze drony ranking', 'Najlepsze drony do 2000 zł ranking'],
  },
  {
    title: 'Ranking słuchawek bezprzewodowych',
    links: ['Najlepsze myszki do 500 zł ranking', 'Najlepsze napędzarki i napędy CD, DVD i Blu-ray ranki…', 'Najlepsze nakładki do słuchawek ranking', 'Najlepsza nawigacja samochodowa GPS ranking', 'Najlepsze nawilżacze powietrza ranking'],
  },
];

const SUBCATEGORIES = [
  ['Game Boy Advance', 'Konsole Xbox 360', 'Konsole Xbox One', 'Xbox One X', 'Xbox One S', 'Używane konsole Xbox One', 'Konsole Nintendo 3DS', 'Konsole Nintendo DS'],
  ['Nintendo Switch', 'Nintendo Wii', 'Konsole PS5 (PlayStation 5)', 'PlayStation Move (PS3)', 'Używane konsole PS3', 'Konsole PS4 (PlayStation 4)', 'Używane konsole PS4', 'PlayStation VR (PS4)'],
  ['Sony PS Vita', 'Sony PSP', 'Używane konsole Sony PSP', 'Automaty do gier', 'Konsole Pegasus', 'Smartfony', 'iPhone', 'Xiaomi smartfony'],
  ['Samsung Galaxy S10', 'Huawei smartfony', 'Samsung smartfony', 'Samsung Galaxy S22', 'Samsung Galaxy S22+', 'Samsung Galaxy S22 Ultra', 'Samsung Galaxy S21 FE 5G', 'Black Friday'],
];

const banner = (b) => `
  <section class="sponsor">
    <div>
      <p class="eyebrow">${esc(b.eyebrow)}</p>
      <h2>${esc(b.headline)}</h2>
      <p class="cap">${esc(b.footnote)}</p>
    </div>
    <p class="marks"><span>${esc(b.action)}</span><span>${esc(b.marks[0])}</span><span>${esc(b.marks[1])}</span></p>
  </section>`;

const rankings = (columns) => `
  <div class="ranks">${columns
    .map(
      (c) => `<article class="rank"><div class="pimg">zdjęcie</div><p class="t">${esc(c.title)}</p><ul>${c.links
        .map((l) => `<li>${plainLink(l)}</li>`)
        .join('')}</ul></article>`,
    )
    .join('')}</div>
  <p class="cap">${plainLink('POKAŻ WIĘCEJ')}</p>`;

const linkColumns = (columns) => `
  <div class="linkcols">${columns.map((col) => `<ul>${col.map((l) => `<li>${plainLink(l)}</li>`).join('')}</ul>`).join('')}</div>`;

const render = (args) =>
  mount(
    document.createElement('div'),
    page({
      header: HEADER,
      head: `<div class="head"><h1>${esc(args.title)}</h1></div>${categoryTiles(CATEGORIES)}${banner(BANNER)}`,
      body: [
        carousel({ title: 'Wybrane dla Ciebie', tiles: FOR_YOU, loading: args.loading }),
        carousel({ title: 'Sprawdź dostępne okazje', more: 'Więcej', tiles: DEALS, loading: args.loading }),
        carousel({ title: 'Smart! okazja', more: 'Więcej', tiles: SMART_DEALS, loading: args.loading }),
        carousel({ title: 'Może tego szukasz?', more: 'Więcej ofert', tiles: MAYBE, loading: args.loading }),
        args.loading
          ? carousel({ title: 'Rankingi', more: 'Więcej', loading: true })
          : carousel({ title: 'Rankingi', more: 'Więcej', tiles: [], loading: false }) && rankings(RANKINGS),
        args.loading ? carousel({ title: 'Polecane podkategorie', loading: true }) : linkColumns(SUBCATEGORIES),
      ].join(''),
      currentStory: args.currentStory,
      note: args.note,
    }),
  );

export default { title: 'Catalog view', render };

const NOTE =
  'register: docs/raw/Elektronika - Allegro … .png (screenshot read field by field) · D11 (S2 listing is in scope) · tile cut-offs differ per tile in the capture (13:00 … 19:40) and two tiles carry no cut-off at all';

export const Default = {
  name: 'Default',
  parameters: { __id: 'catalog-view--default' },
  args: {
    title: 'Elektronika',
    currentStory: STORIES.catalog,
    note: `${NOTE} · the \`Może tego szukasz?\` row carries no PAY line and no delivery sentence — rendered as captured, not as an omission · the header search button is the click-through to the search view (element 02), the first offer is not a link target in this gallery`,
  },
};

export const Loading = {
  name: 'Loading',
  parameters: { __id: 'catalog-view--loading' },
  args: {
    title: 'Elektronika',
    currentStory: STORIES.catalogLoading,
    loading: true,
    note: 'same view while the carousels are fetching — every strip renders skeletons, the header, the category tiles and the sponsored banner stay painted because they are not part of the offer read · register: nothing in the capture shows a loading state; the skeleton shape is ' + '(assumption)',
  },
};
