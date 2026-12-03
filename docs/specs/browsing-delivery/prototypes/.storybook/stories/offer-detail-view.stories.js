// Element 03 — Offer detail view (PDP). One export per meaningful state; the ids are fixed by
// `prototypes/.storybook/flows.json`, so each story carries an explicit `__id`.
//
// Every string, number and price comes from `docs/raw/UGREEN CM511 15596 Hub USB-C 5w1 3x USB 3.0 HDMI 4K PD 100W,
// 6941876215966 • Cena • Opinie - Allegro.png` read 2026-12-03 unless the note says `(assumption)`.
// No fetching, no state, no business logic: the renderer owns nothing, each story owns its data.
import { STORIES, esc, mount, plainLink, link, breadcrumb, gallery, paramsTable, priceBlock, sellerLine, badge, stepper, button, carousel, page } from './_ui.js';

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

const CRUMBS = [
  { label: 'Allegro' },
  { label: 'Elektronika' },
  { label: 'Komputery' },
  { label: 'Urządzenia sieciowe' },
  { label: 'Huby USB' },
  { label: 'UGREEN CM511 15596 Hub USB-C 5w1 3x USB 3.0 HDMI 4K PD 100W', current: true },
];

const TITLE = 'UGREEN Hub Adapter Stacja Revodok USB-C Do 3xUSB USB-C HDMI 4K 30Hz PD 100W';

const PARAMS = [
  ['Stan', 'Nowy'],
  ['Faktura', 'Wystawiam fakturę VAT'],
  ['Producent', 'Ugreen'],
  ['Waga produktu z opakowaniem jednostkowym', '0,2 kg'],
  ['EAN (GTIN)', '6941876215966'],
  ['Kod producenta', '15596'],
  ['Liczba portów', '5'],
  ['Stan opakowania', 'oryginalne'],
  ['Certyfikaty zgodności', 'CE'],
];

const COLORS = ['#8d9099', '#a7a9ad', '#b9bbc0', '#9fa3a9', '#c6c8cc', '#d4d6da', '#b0b3b8', '#8f9298', '#c2c4c8', '#a2a5ab', '#9598a0'];

const swatches = (n, more) => `
  <div class="swatches" style="display:flex;flex-wrap:wrap;gap:6px">
    ${Array.from({ length: n }, (_, i) => `<span style="width:54px;height:54px;border:1px solid ${i === 0 ? '#ff5a00' : '#d8dee6'};border-radius:6px;background:${i === 0 ? '#fff' : '#f7f8fa'};display:grid;place-items:center"><span style="width:30px;height:30px;border-radius:3px;background:${COLORS[i % COLORS.length]}"></span></span>`).join('')}
    ${more ? `<span class="cap" style="align-self:center">+${more}</span>` : ''}
  </div>`;

const portOptions = (selected) => `
  <div style="display:flex;gap:8px">
    ${['1', '4', '5', '6', '10']
      .map(
        (p) =>
          `<span style="min-width:42px;text-align:center;padding:7px 10px;border:1px solid ${p === selected ? '#ff5a00' : '#d8dee6'};border-radius:6px;${p === selected ? 'font-weight:600' : ''}">${p}</span>`,
      )
      .join('')}
  </div>`;

const otherSellers = (o) => `
  <div class="card others">
    <h3>Ten produkt od innych sprzedających (${esc(o.count)}) <span class="chev">›</span></h3>
    <p class="cap">NAJTANIEJ</p>
    <p class="row-line">NOWY <b>${esc(o.cheapestNew)}</b></p>
    <p class="cap">lub</p>
    <p class="row-line">OUTLET <b>${esc(o.outlet)}</b></p>
    <p class="cap">NAJSZYBCIEJ</p>
    <p class="row-line"><b>${esc(o.fastest)}</b> ${badge('SMART!', 'smart')}</p>
    <p class="cap">${esc(o.fastestEta)}</p>
  </div>`;

const delivery = ({ eta, cost, freeWhen, inBasket, returns }) => `
  <div class="card ship">
    <h3>Przewidywana dostawa</h3>
    ${eta ? `<p><b>${esc(eta)}</b></p><p class="cap">${esc(cost)}</p>` : `<p class="cap" data-state="eta-unknown">no delivery line — the estimate is unknown, so nothing is printed</p>`}
    ${freeWhen ? `<p class="cap">${esc(freeWhen)}</p>` : ''}
    ${inBasket ? `<p class="cap">Dodaj do tej samej przesyłki — ${esc(inBasket)}</p>` : ''}
    <p class="cap">Darmowa dostawa SMART ▬▬▬ Osiągnięty</p>
    <p class="cap">${esc(returns)} — Allegro Ochrona Kupujących | Reklamacja | Gwarancja</p>
  </div>`;

const render = (args) =>
  mount(
    document.createElement('div'),
    page({
      header: HEADER,
      layout: 'offer',
      head: `${breadcrumb(CRUMBS)}
        <div class="head" style="display:flex;gap:10px;align-items:center;grid-column:1/-1">
          ${link('‹ wróć do katalogu', STORIES.catalog, 'back-to-catalog')}
          <span class="cap">Stan: ${esc(args.condition)}</span>
        </div>`,
      body: `
        <section class="card left">
          <h1 style="font-size:20px;font-weight:500;margin:0 0 8px">${esc(TITLE)}</h1>
          <p class="cap">★ ${esc(args.rating)} (${esc(args.ratings)}) | ${esc(args.bought)}</p>
          ${gallery({ thumbs: ['1', '2', '3', '4', '5'], main: `${TITLE} — zdjęcie produktu` })}
          ${carousel({ title: 'Odkryj podobne produkty', more: 'Sponsorowane ⓘ', tiles: [{ price: '99,50 zł', title: 'Hub Adapter 6w1 UGREEN CM512…' }, { price: '189,99 zł', title: 'BASEUS HUB USB-C 6W1 HDMI 4K…' }, { price: '65,41 zł', title: 'ADAPTER PRZEJŚCIÓWKA USB 3.2…' }] })}
          <h2 style="margin-top:16px">Parametry</h2>
          ${paramsTable(PARAMS)}
        </section>
        <section class="right">
          <div class="card">
            ${sellerLine({ prefix: 'od', name: 'Oficjalny sklep UGREEN', badgeLabel: 'Firma', recommends: '99,5%' })}
            ${priceBlock({ price: '85,67 zł', smart: true, payLater: true, note: 'kup teraz zapłać w nowym roku · cashback do 10%' })}
            <p class="cap">${esc(args.boughtOffer)}</p>
            <p class="cap">Pokaż warianty od innych sprzedających <span class="toggle">◯</span></p>
            <p class="cap" style="margin-top:10px">Kolor/Wzór</p>
            ${swatches(11, 3)}
            <p class="cap" style="margin-top:10px">Liczba portów</p>
            ${portOptions('5')}
            <p class="cap" style="margin-top:10px">Liczba sztuk</p>
            ${stepper({ value: 1, decreaseDisabled: true })}
            <div class="ctas" style="margin-top:12px">
              ${args.availability === 'available' ? button({ id: 'add-to-basket', label: 'DODAJ DO KOSZYKA', primary: true }) : button({ id: 'add-to-basket', label: 'DODAJ DO KOSZYKA', primary: true, disabled: true, reason: args.blockedReason })}
              ${args.availability === 'available' ? button({ id: 'buy-now', label: 'KUP I ZAPŁAĆ' }) : button({ id: 'buy-now', label: 'KUP I ZAPŁAĆ', disabled: true, reason: args.blockedReason })}
            </div>
            ${delivery({ eta: args.eta, cost: 'za 0 zł ze SMART', freeWhen: '', inBasket: 'Ten przedmiot jest już w Twoim koszyku', returns: 'Zwrot za darmo – 14 dni' })}
          </div>
          ${otherSellers({ count: '71', cheapestNew: '58,88 zł', outlet: '98,99 zł', fastest: '85,67 zł', fastestEta: 'Przed mikołajkami (jutro) – kup do 18:00' })}
        </section>`,
      currentStory: args.currentStory,
      note: args.note,
    }),
  );

export default { title: 'Offer detail view', render };

const NOTE =
  'register: docs/raw/UGREEN CM511 … .png · element 04 owns identity, variants, price and availability; dieser view renders them';

export const Default = {
  name: 'Default',
  parameters: { __id: 'offer-detail-view--default' },
  args: {
    condition: 'Nowy',
    rating: '4,87',
    ratings: '79 ocen',
    bought: '160 osób kupiło',
    boughtOffer: '128 osób kupiło tę ofertę',
    availability: 'available',
    eta: 'Przed mikołajkami (jutro) – kup do 18:00',
    currentStory: STORIES.offer,
    note: `${NOTE} · the capture shows two "bought" counters (160 product-level by the rating, 128 offer-level in the price panel) — both rendered, they are not the same number`,
  },
};

export const OutOfStock = {
  name: 'Out of stock',
  parameters: { __id: 'offer-detail-view--out-of-stock' },
  args: {
    condition: 'Nowy',
    rating: '4,87',
    ratings: '79 ocen',
    bought: '160 osób kupiło',
    boughtOffer: '128 osób kupiło tę ofertę',
    availability: 'outOfStock',
    blockedReason: 'brak w magazynie — produkt niedostępny',
    eta: null,
    currentStory: STORIES.offerOutOfStock,
    note: `${NOTE} · D9: \`outOfStock\` blocks the hand-off with a stated reason. D15: stock is the delay, so the estimate may be \`unknown\` and the delivery line is then absent — the buttons stay blocked with the reason stated and no date is invented to fill the space`,
  },
};

export const Unavailable = {
  name: 'Unavailable',
  parameters: { __id: 'offer-detail-view--unavailable' },
  args: {
    condition: 'Nowy',
    rating: '4,87',
    ratings: '79 ocen',
    bought: '160 osób kupiło',
    boughtOffer: '128 osób kupiło tę ofertę',
    availability: 'unavailable',
    blockedReason: 'oferta została wycofana',
    eta: null,
    currentStory: STORIES.offerUnavailable,
    note: `${NOTE} · \`unavailable\` is terminal for the customer: the page may stay reachable while the offer is withdrawn, and the hand-off is refused with the reason stated`,
  },
};

export const EtaUnknown = {
  name: 'Delivery estimate unknown',
  parameters: { __id: 'offer-detail-view--eta-unknown' },
  args: {
    condition: 'Nowy',
    rating: '4,87',
    ratings: '79 ocen',
    bought: '160 osób kupiło',
    boughtOffer: '128 osób kupiło tę ofertę',
    availability: 'available',
    eta: null,
    currentStory: STORIES.offerEtaUnknown,
    note: `${NOTE} · the estimate cannot be computed, so the delivery line is absent while the price, variants and the hand-off stay (basket Q22/D24: \`unknown\` hides the line, it never prints a guess)`,
  },
};
