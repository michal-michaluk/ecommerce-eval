// Shared low-fi markup for the browsing-delivery prototype (spec elements 01 catalog, 02 search, 03 offer detail).
// No business logic: every story owns its data, this module only renders and navigates.

const CSS = `
  :root { --ink:#1b1f24; --muted:#5c6672; --line:#d8dee6; --bg:#f2f4f7; --brand:#ff5a00; --ok:#1f7a45; --bad:#b3261e; --warn:#8a5a00 }
  * { box-sizing:border-box }
  body { margin:0; font:14px/1.45 -apple-system,Segoe UI,Roboto,sans-serif; color:var(--ink); background:var(--bg) }
  header.app { display:flex; gap:14px; align-items:center; padding:10px 18px; background:#fff; border-bottom:1px solid var(--line) }
  .logo { color:var(--brand); font-weight:700; font-size:19px; letter-spacing:-.02em }
  .search { flex:1; display:flex; align-items:stretch; gap:8px; max-width:760px }
  .search .box { flex:1; display:flex; align-items:center; gap:8px; border:1px solid var(--line); border-radius:6px; padding:7px 10px; font-size:13px }
  .search .ph { color:var(--muted) }
  .search .tools { margin-left:auto; display:flex; gap:8px; font-size:10px; color:var(--muted) }
  .search .scope { display:flex; align-items:center; gap:6px; border:1px solid var(--line); border-radius:6px; padding:7px 10px; font-size:13px; white-space:nowrap }
  .search button.primary { background:var(--brand); border-color:var(--brand); font-weight:600; letter-spacing:.02em }
  .icons { display:flex; gap:9px; align-items:center }
  .ico { position:relative; display:grid; place-items:center; width:46px; height:26px; border:1px dashed var(--line); border-radius:4px; font-size:9px; line-height:1.05; color:var(--muted); text-align:center }
  .ico .n { position:absolute; top:-6px; right:-5px; min-width:15px; height:15px; border-radius:9px; background:var(--brand); color:#fff; font-size:10px; display:grid; place-items:center; padding:0 3px }
  .account { font-size:13px; white-space:nowrap; color:var(--ink) }
  .proto { display:flex; gap:14px; align-items:center; flex-wrap:wrap; padding:6px 18px; background:#fffbe8; border-bottom:1px dashed #d9c88a; font-size:12px }
  .proto b { color:var(--warn); text-transform:uppercase; letter-spacing:.04em }
  .proto a { color:var(--ink); text-decoration:none; border-bottom:1px dotted var(--muted) }
  .proto a[aria-current] { font-weight:600; border-bottom-style:solid }
  main { padding:14px 18px 30px; max-width:1180px; display:grid; gap:14px }
  main.split { grid-template-columns:262px 1fr; align-items:start }
  main.offer { grid-template-columns:1fr 372px; align-items:start }
  .head { display:flex; gap:12px; align-items:baseline; flex-wrap:wrap; grid-column:1/-1 }
  .head h1 { font-size:22px; font-weight:500; margin:0 }
  .head .sub { font-size:13px; color:var(--muted) }
  .head .aside { margin-left:auto; font-size:13px }
  .card { background:#fff; border:1px solid var(--line); border-radius:6px; padding:14px }
  .crumbs { font-size:12px; color:var(--muted); display:flex; gap:6px; align-items:baseline; flex-wrap:wrap; grid-column:1/-1 }
  .crumbs a { color:var(--muted) }
  .crumbs .cur { color:var(--ink) }
  .crumbs .sep { color:var(--line) }
  h2 { font-size:15px; font-weight:600; margin:0 0 10px }
  h3 { font-size:13px; font-weight:600; margin:0 }
  p { margin:0 }
  .cap { font-size:11px; color:var(--muted) }
  .badge { display:inline-block; font-size:10px; line-height:1.5; padding:0 5px; border-radius:3px; border:1px solid var(--line); background:#f4f6f9; color:var(--muted); white-space:nowrap; vertical-align:middle }
  .badge.smart { color:#8a4b00; border-color:#e9c9a4; background:#fdf1e3 }
  .badge.pay { color:#fff; border-color:#1a2a6c; background:#1a2a6c }
  .badge.discount { color:#0f6b3a; border-color:#b7dcc6; background:#eaf6ef }
  .badge.ok { color:var(--ok); border-color:#b7dcc6; background:#eaf6ef }
  .badge.bad { color:var(--bad); border-color:#f0c2c0; background:#fdf5f5 }
  .badge.new { color:var(--ink); border-color:var(--line); background:#fff }
  .assume { font-size:11px; color:var(--warn); border:1px dashed #e6d6a8; border-radius:4px; padding:0 4px; white-space:nowrap }
  button { font:inherit; padding:7px 12px; border-radius:6px; border:1px solid var(--line); background:#fff; cursor:pointer }
  button.primary { background:var(--brand); color:#fff; border-color:var(--brand); font-weight:600 }
  button[disabled] { opacity:.45; cursor:not-allowed }
  a { color:#0057b8 }
  .why { font-size:11px; color:var(--muted); max-width:330px }
  .act { display:grid; gap:4px; justify-items:start }
  .eyebrow { font-size:11px; color:var(--muted); text-transform:uppercase; letter-spacing:.04em }
  .note { grid-column:1/-1; font-size:12px; color:var(--muted); border-top:1px dashed var(--line); padding-top:10px; margin:0 }
  .cats { list-style:none; display:grid; grid-template-columns:repeat(10,1fr); gap:10px; margin:0; padding:14px; background:#fff; border:1px solid var(--line); border-radius:6px; grid-column:1/-1 }
  .cats li { display:grid; gap:5px; justify-items:center; text-align:center; font-size:11px }
  .cat-img { width:100%; aspect-ratio:1; border:1px dashed var(--line); border-radius:8px; background:#fff7f2 }
  .sponsor { grid-column:1/-1; display:flex; gap:18px; align-items:center; padding:16px 18px; color:#fff; background:#12308f; border-radius:6px }
  .sponsor h2 { margin:0; font-size:20px; font-weight:500 }
  .sponsor .marks { margin-left:auto; display:flex; gap:14px; align-items:center; font-weight:700; font-size:16px }
  .sponsor .cap { color:#c9d4f5 }
  .sponsor button { background:transparent; color:#ffd23f; border-color:transparent; font-weight:700 }
  .strip { grid-column:1/-1 }
  .strip-head { display:flex; gap:10px; align-items:baseline; margin-bottom:8px }
  .strip-head h2 { font-size:19px; font-weight:500; margin:0 }
  .strip-head a { font-size:12px }
  .strip-body { display:grid; grid-auto-flow:column; grid-auto-columns:186px; gap:12px; overflow-x:auto; padding-bottom:6px }
  .ptile { position:relative; display:grid; gap:5px; align-content:start; background:#fff; border:1px solid var(--line); border-radius:6px; padding:8px; font-size:12px }
  .pimg { aspect-ratio:1; border:1px dashed var(--line); border-radius:4px; display:grid; place-items:center; color:var(--muted); font-size:10px; text-align:center; background:#fafbfc }
  .ptile .heart { position:absolute; top:8px; right:8px; font-size:14px; color:var(--muted) }
  .ptitle { display:-webkit-box; -webkit-line-clamp:3; -webkit-box-orient:vertical; overflow:hidden; min-height:36px }
  .pprice { font-size:15px; font-weight:600; white-space:nowrap }
  .struck { font-size:11px; color:var(--muted); display:flex; gap:4px; align-items:baseline; flex-wrap:wrap }
  .eta { font-size:11px; color:var(--ok); display:flex; gap:4px; align-items:baseline }
  .payline { display:flex; gap:4px; align-items:center; font-size:11px; color:var(--muted); flex-wrap:wrap }
  .ranks { display:grid; grid-template-columns:repeat(4,1fr); gap:12px }
  .rank { display:grid; gap:6px; align-content:start; background:#fff; border:1px solid var(--line); border-radius:6px; padding:10px }
  .rank .pimg { aspect-ratio:16/9 }
  .rank .t { font-size:12px; font-weight:600; background:#f4f6f9; border-radius:3px; padding:6px 8px }
  .rank ul, .linkcols ul { list-style:none; margin:0; padding:0; display:grid; gap:5px; font-size:11.5px }
  .linkcols { display:grid; grid-template-columns:repeat(4,1fr); gap:14px; font-size:12px }
  .linkcols li { margin:0 }
  .sk .pimg, .sk .bar { background:#eef1f4; border-color:#eef1f4; color:transparent }
  .sk .bar { height:10px; border-radius:3px; background:#eef1f4 }
  .sk .bar.short { width:60% }
  .facets { display:grid; gap:0; background:#fff; border:1px solid var(--line); border-radius:6px; padding:0 14px }
  .facet { padding:12px 0; border-bottom:1px solid var(--line) }
  .facet:last-child { border-bottom:0 }
  .facet > header { display:flex; gap:8px; align-items:center }
  .facet > header .chev { margin-left:auto; color:var(--muted); font-size:12px }
  .fcap { font-size:11px; color:var(--muted); margin:6px 0 2px }
  .facet ul { list-style:none; margin:8px 0 0; padding:0; display:grid; gap:7px }
  .facet.chips ul { display:flex; flex-wrap:wrap; gap:6px }
  .chip { font-size:12px; padding:5px 9px; border-radius:4px; border:1px solid var(--line); background:#fff }
  .chip.on { border-color:var(--brand); box-shadow:inset 0 0 0 1px var(--brand) }
  .frow { display:flex; gap:8px; align-items:center; font-size:12.5px }
  .frow .n { color:var(--muted) }
  .frow[data-off] { color:#b9c0c9 }
  .fmore { font-size:11px; margin-top:8px; display:inline-block }
  .price-inputs { display:flex; gap:6px; align-items:center; margin-top:10px; font-size:12px; color:var(--muted) }
  .price-inputs .in { flex:1; border:1px solid var(--line); border-radius:4px; padding:5px 8px; color:var(--muted) }
  input[type=checkbox], input[type=radio] { width:15px; height:15px; margin:0; accent-color:var(--brand) }
  .subcats { display:grid; gap:6px; font-size:12.5px }
  .subcats a { display:flex; gap:5px; color:#0057b8 }
  .subcats .n { color:var(--muted) }
  .toolbar { display:flex; gap:12px; align-items:center; font-size:12.5px; color:var(--muted) }
  .toolbar select { font:inherit; font-size:12.5px; padding:5px 8px; border:1px solid var(--line); border-radius:4px; background:#fff; color:var(--ink) }
  .toolbar .pager { margin-left:auto; display:flex; gap:8px; align-items:center }
  .toolbar .pager .pg { border:1px solid var(--line); border-radius:4px; padding:3px 9px; background:#fff; color:var(--ink) }
  .results { display:grid; gap:0; background:#fff; border:1px solid var(--line); border-radius:6px }
  .row { display:grid; grid-template-columns:150px 1fr 300px; gap:16px; padding:16px; border-bottom:1px solid var(--line) }
  .row:last-child { border-bottom:0 }
  .rimg { aspect-ratio:1; border:1px dashed var(--line); border-radius:4px; display:grid; place-items:center; font-size:10px; color:var(--muted); text-align:center; background:#fafbfc }
  .rbody { display:grid; gap:6px; align-content:start }
  .rtitle { font-size:14px; font-weight:600; color:var(--ink); text-decoration:none }
  .rating { font-size:12px; display:flex; gap:5px; align-items:baseline }
  .rating .stars { color:var(--brand); letter-spacing:1px }
  .bought { font-size:12px; color:var(--muted) }
  .bought b { color:var(--ink) }
  .rattrs { font-size:12px; color:var(--muted); display:flex; gap:14px; flex-wrap:wrap }
  .rside { display:grid; gap:6px; align-content:start; border-left:1px solid var(--line); padding-left:16px }
  .rside .rhead { display:flex; justify-content:space-between; font-size:11px; color:var(--muted) }
  .ctas { display:flex; gap:10px; align-items:center }
  .ctas button { flex:1 }
  .heart { font-size:16px; color:var(--muted) }
  .empty { display:grid; gap:12px; justify-items:center; text-align:center; padding:34px 18px }
  .empty h2 { font-size:18px }
  .empty .act { justify-items:center }
  .pdp-title { display:grid; gap:6px }
  .pdp-title h1 { font-size:20px; margin:0; line-height:1.3 }
  .gallery { display:grid; grid-template-columns:repeat(5,64px) 1fr; gap:10px; align-items:start }
  .gallery .th { aspect-ratio:1; border:1px solid var(--line); border-radius:4px; background:#fafbfc; display:grid; place-items:center; font-size:9px; color:var(--muted); text-align:center }
  .gallery .th.on { border-color:var(--brand) }
  .gallery .main { grid-column:6; grid-row:1 / span 5; border:1px dashed var(--line); border-radius:6px; min-height:320px; display:grid; place-items:center; color:var(--muted); font-size:11px }
  .ptable { display:grid; grid-template-columns:1fr 1fr; gap:1px; background:var(--line); border:1px solid var(--line) }
  .ptable .cell { display:grid; grid-template-columns:150px 1fr; gap:10px; padding:9px 12px; background:#fff; font-size:12.5px }
  .ptable .k { color:var(--muted) }
  .swatches { display:grid; grid-template-columns:repeat(6,1fr); gap:8px }
  .sw { aspect-ratio:1; border:1px solid var(--line); border-radius:4px; background:#fafbfc; display:grid; place-items:center; font-size:9px; color:var(--muted) }
  .sw.on { border-color:var(--brand); box-shadow:inset 0 0 0 1px var(--brand) }
  .choices { display:flex; gap:6px; flex-wrap:wrap }
  .choices .c { border:1px solid var(--line); border-radius:4px; padding:4px 12px; font-size:12.5px; background:#fff }
  .choices .c.on { border-color:var(--brand); box-shadow:inset 0 0 0 1px var(--brand); font-weight:600 }
  .qty { display:inline-flex; align-items:center; border:1px solid var(--line); border-radius:6px; overflow:hidden }
  .qty button { border:0; border-radius:0; padding:3px 10px; background:#fff }
  .qty span { padding:3px 14px; border-left:1px solid var(--line); border-right:1px solid var(--line); font-size:13px }
  .toggle { display:inline-flex; width:40px; height:20px; border-radius:12px; border:1px solid var(--line); background:#f2f4f7; align-items:center; padding:2px }
  .toggle .knob { width:14px; height:14px; border-radius:50%; background:#fff; border:1px solid var(--line) }
  .toggle.on { justify-content:flex-end; background:var(--brand); border-color:var(--brand) }
  .facts { display:grid; gap:0 }
  .fact { display:flex; gap:10px; align-items:baseline; padding:9px 0; border-bottom:1px solid var(--line); font-size:12.5px }
  .fact:last-child { border-bottom:0 }
  .fact > :first-child { color:var(--muted); min-width:132px }
  .fact .tail { margin-left:auto; text-align:right; white-space:nowrap }
  .progress { height:4px; border-radius:2px; background:#e9edf2; overflow:hidden; margin-top:6px }
  .progress > span { display:block; height:100%; width:100%; background:#2b1a6b }
  .seller { display:grid; gap:4px }
  .seller .line { display:flex; gap:8px; align-items:center; font-size:13px; flex-wrap:wrap }
  .others { display:grid; gap:8px }
  .others .opt { display:flex; gap:10px; align-items:baseline; font-size:12.5px; padding:8px 0; border-bottom:1px dashed var(--line) }
  .others .opt:last-child { border-bottom:0 }
  .others .opt .lab { min-width:86px; font-weight:600; font-size:11px; text-transform:uppercase; letter-spacing:.03em }
  .others .opt .val { margin-left:auto; text-align:right }
`;

const STORIES = {
  catalog: 'catalog-view--default',
  catalogLoading: 'catalog-view--loading',
  search: 'search-view--default',
  searchEmpty: 'search-view--empty',
  searchFiltered: 'search-view--filtered',
  offer: 'offer-detail-view--default',
  offerOutOfStock: 'offer-detail-view--out-of-stock',
  offerUnavailable: 'offer-detail-view--unavailable',
  offerEtaUnknown: 'offer-detail-view--eta-unknown',
};

const esc = (s) =>
  String(s).replace(/[&<>"]/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' })[c]);

// PLN, 2 decimals, pl-PL format (spec §Properties, D14 at the presentation boundary).
const pln = (amount) => new Intl.NumberFormat('pl-PL', { style: 'currency', currency: 'PLN' }).format(amount);

const assume = '<span class="assume">(assumption)</span>';

// Storybook 8 manager URL form: ?path=/story/<id>. Absolute, because a relative URL assigned from inside the
// preview iframe resolves against iframe.html and would drop the manager chrome (sidebar) entirely.
function go(storyId) {
  const url = window.location.origin + '/?path=/story/' + storyId;
  try {
    window.parent.location.href = url;
  } catch (e) {
    window.location.href = url;
  }
}

// One delegated listener per canvas: a disabled control never fires and never navigates.
function mount(canvas, html) {
  canvas.innerHTML = `<style>${CSS}</style>` + html;
  canvas.addEventListener('click', (e) => {
    const el = e.target.closest('[data-go]');
    if (!el) return;
    e.preventDefault();
    if (el.disabled || el.getAttribute('aria-disabled') === 'true') return;
    go(el.dataset.go);
  });
  return canvas;
}

function button({ id = '', label, go: target, primary, disabled, reason, reasonAssumption }) {
  const attrs = [
    id ? `id="${id}"` : '',
    primary && !disabled ? 'class="primary"' : '',
    disabled ? 'disabled' : '',
    target && !disabled ? `data-go="${target}"` : '',
  ]
    .filter(Boolean)
    .join(' ');
  const why = disabled && reason ? `<span class="why">${esc(reason)}${reasonAssumption ? ' ' + assume : ''}</span>` : '';
  return why ? `<span class="act">${`<button ${attrs}>${esc(label)}</button>`}${why}</span>` : `<button ${attrs}>${esc(label)}</button>`;
}

const link = (label, target, id = '') =>
  `<a href="#" ${id ? `id="${id}"` : ''} data-go="${target}">${esc(label)}</a>`;

const plainLink = (label, id = '') => `<a href="#" ${id ? `id="${id}"` : ''}>${esc(label)}</a>`;

function checkbox({ id = '', label, checked, disabled, go: target }) {
  const attrs = [
    'type="checkbox"',
    id ? `id="${id}"` : '',
    checked ? 'checked' : '',
    disabled ? 'disabled' : '',
    target && !disabled ? `data-go="${target}"` : '',
  ]
    .filter(Boolean)
    .join(' ');
  const box = `<input ${attrs}>`;
  return label ? `<label class="frow">${box}<span>${esc(label)}</span></label>` : box;
}

function radio({ name, label, checked }) {
  return `<label class="frow"><input type="radio" name="${name}" ${checked ? 'checked' : ''}><span>${esc(label)}</span></label>`;
}

const stepper = ({ value, decreaseDisabled }) => `
  <span class="qty">
    <button ${decreaseDisabled ? 'disabled' : ''} aria-label="zmniejsz ilość">−</button><span>${esc(value)}</span><button aria-label="zwiększ ilość">+</button>
  </span>`;

const badge = (label, tone = '') => `<span class="badge${tone ? ' ' + tone : ''}">${esc(label)}</span>`;

const stars = (value) => {
  const filled = Math.round(value);
  return `<span class="stars">${'★'.repeat(filled)}${'☆'.repeat(5 - filled)}</span>`;
};

const appHeader = ({ query, placeholder = 'czego szukasz?', scope, submit, submitId, submitGo, icons = [], account = 'Michał' }) => `
  <header class="app">
    <span class="logo">allegro</span>
    <div class="search">
      <span class="box">${query ? `<span>${esc(query)}</span>` : `<span class="ph">${esc(placeholder)}</span>`}<span class="tools"><span>lista</span><span>aparat</span></span></span>
      <span class="scope">${esc(scope)} ▾</span>
      ${button({ id: submitId, label: submit, go: submitGo, primary: true })}
    </div>
    <span class="icons">${icons
      .map((i) => `<span class="ico">${esc(i.label)}${i.badge ? `<span class="n">${esc(i.badge)}</span>` : ''}</span>`)
      .join('')}</span>
    <span class="account">${esc(account)} ▾</span>
  </header>`;

const breadcrumb = (items) =>
  `<nav class="crumbs">${items
    .map((it, i) => {
      const sep = i ? '<span class="sep">/</span>' : '';
      if (it.go) return `${sep}<a href="#" ${it.id ? `id="${it.id}"` : ''} data-go="${it.go}">${esc(it.label)}</a>`;
      return `${sep}<span${it.current ? ' class="cur"' : ''}>${esc(it.label)}${it.assumption ? ' ' + assume : ''}</span>`;
    })
    .join('')}</nav>`;

const categoryTiles = (labels) => `
  <ul class="cats">${labels.map((l) => `<li><span class="cat-img"></span><span>${esc(l)}</span></li>`).join('')}</ul>`;

const etaLine = (eta) => (eta ? `<p class="eta">${esc(eta)}</p>` : '');

const payLine = () => `<p class="payline">zapłać później z ${badge('PAY', 'pay')}</p>`;

const productTile = (t) => `
  <article class="ptile"${t.offerId ? ` id="${t.offerId}" data-go="${STORIES.offer}" role="link" tabindex="0"` : ''}>
    <span class="heart" aria-hidden="true">♡</span>
    <div class="pimg">zdjęcie<br>produktu</div>
    ${t.tags ? `<div>${t.tags.map((x) => badge(x.label, x.tone)).join(' ')}</div>` : ''}
    ${t.struck ? `<p class="struck">${t.discount ? badge(t.discount, 'discount') : ''}<s>${esc(t.struck)}</s><span>· cena z 30 dni</span></p>` : ''}
    <p class="pprice">${esc(t.price)} ${t.smart === false ? '' : badge('SMART!', 'smart')}</p>
    <p class="ptitle">${esc(t.title)}</p>
    ${t.pay === false ? '' : payLine()}
    ${etaLine(t.eta)}
  </article>`;

const skeleton = () => `
  <article class="ptile sk">
    <div class="pimg">…</div>
    <p class="bar"></p><p class="bar short"></p><p class="bar"></p><p class="bar short"></p>
  </article>`;

const carousel = ({ title, more, tiles, loading }) => `
  <section class="strip">
    <div class="strip-head"><h2>${esc(title)}</h2>${more ? plainLink(more) : ''}</div>
    <div class="strip-body">${
      loading ? Array.from({ length: 6 }, skeleton).join('') : (tiles || []).map(productTile).join('')
    }</div>
  </section>`;

const facetRow = (kind) => (it) => {
  const mark =
    kind === 'radio'
      ? `<input type="radio" name="${esc(it.group || 'facet')}" ${it.checked ? 'checked' : ''} ${it.disabled ? 'disabled' : ''}>`
      : `<input type="checkbox" ${it.checked ? 'checked' : ''} ${it.disabled ? 'disabled' : ''}>`;
  return `<li class="frow"${it.disabled ? ' data-off' : ''}>${mark}<span>${esc(it.label)}</span>${
    it.count !== undefined ? `<span class="n">(${esc(it.count)})</span>` : ''
  }</li>`;
};

const facetGroup = (g) => `
  <section class="facet${g.kind === 'chip' ? ' chips' : ''}">
    <header><h3>${esc(g.title)}</h3><span class="chev">${g.collapsed ? '⌄' : '⌃'}</span></header>
    ${g.caption ? `<p class="fcap">${esc(g.caption)}${g.captionAssumption ? ' ' + assume : ''}</p>` : ''}
    ${
      g.kind === 'chip'
        ? `<ul>${(g.items || []).map((it) => `<li><span class="chip${it.on ? ' on' : ''}">${esc(it.label)}</span></li>`).join('')}</ul>`
        : g.items
          ? `<ul>${g.items.map(facetRow(g.kind || 'check')).join('')}</ul>`
          : ''
    }
    ${g.price ? `<div class="price-inputs"><span class="in">od</span>-<span class="in">do</span></div>` : ''}
    ${g.more ? `<span class="fmore">${plainLink(g.more)}</span>` : ''}
    ${g.collapsed && g.note ? `<p class="cap">${esc(g.note)}</p>` : ''}
  </section>`;

const priceBlock = ({ price, smart, struck, discount, delivery, payLater, note }) => `
  <div class="price-block">
    ${struck ? `<p class="struck">${discount ? badge(discount, 'discount') : ''}<s>${esc(struck)}</s><span>· cena z 30 dni</span></p>` : ''}
    <p class="pprice">${esc(price)} ${smart ? badge('SMART!', 'smart') : ''}</p>
    ${delivery ? `<p class="cap">${esc(delivery)}</p>` : ''}
    ${payLater ? `<p class="payline">zapłać później z ${badge('PAY', 'pay')} <a href="#">sprawdź</a></p>` : ''}
    ${note ? `<p class="cap">${esc(note)}</p>` : ''}
  </div>`;

const resultRow = (r) => `
  <article class="row">
    <div class="rimg">zdjęcie<br>produktu</div>
    <div class="rbody">
      ${r.offerId ? `<a href="#" id="${r.offerId}" data-go="${STORIES.offer}" class="rtitle">${esc(r.title)}</a>` : `<a href="#" class="rtitle">${esc(r.title)}</a>`}
      <p class="rating">${esc(r.rating)} ${stars(r.rating)} <span class="cap">(${esc(r.reviews)})</span></p>
      <p class="bought"><b>${esc(r.bought)}</b> kupiło ostatnio</p>
      <p class="rattrs">${r.attributes.map(([k, v]) => `<span>${esc(k)}: <b>${esc(v)}</b></span>`).join('')}</p>
      ${r.variants ? `<p class="cap">dostępne warianty · <a href="#">zobacz ${esc(r.offers)}</a></p>` : ''}
    </div>
    <div class="rside">
      <p class="rhead"><span>${r.sponsored ? 'Sponsorowane ⓘ' : ''}</span><span>${esc(r.sellerType || '')}</span></p>
      ${priceBlock(r.price)}
      ${r.payLater ? payLine() : ''}
      ${etaLine(r.eta)}
      ${r.cta ? `<div class="ctas">${button({ id: r.cta.id, label: r.cta.label })}<span class="heart" aria-hidden="true">♡</span></div>` : ''}
    </div>
  </article>`;

const gallery = ({ thumbs, main = 'zdjęcie produktu' }) => `
  <div class="gallery">
    ${thumbs.map((t, i) => `<div class="th${i === 0 ? ' on' : ''}">${esc(t)}</div>`).join('')}
    <div class="main">${esc(main)}</div>
  </div>`;

const paramsTable = (rows) => `
  <div class="ptable">${rows
    .map(([k, v]) => `<div class="cell"><span class="k">${esc(k)}</span><span>${esc(v)}</span></div>`)
    .join('')}</div>`;

const sellerLine = ({ prefix, name, badgeLabel, badgeTone, recommends }) => `
  <div class="seller">
    <p class="line">${esc(prefix)} <strong>${esc(name)}</strong></p>
    <p class="line">${badgeLabel ? badge(badgeLabel, badgeTone) : ''}${
      recommends ? `<span class="cap">poleca ${esc(recommends)}</span>` : ''
    }</p>
  </div>`;

// Prototype chrome only (never app chrome): the states are the same three views at different moments, and switching
// between them is not an action of the view — it is a prototype affordance and is labelled as one.
const PROTO_STATES = [
  ['catalog', STORIES.catalog, 'proto-catalog'],
  ['catalog loading', STORIES.catalogLoading, 'proto-catalog-loading'],
  ['search', STORIES.search, 'proto-search'],
  ['search empty', STORIES.searchEmpty, 'proto-search-empty'],
  ['search filtered', STORIES.searchFiltered, 'proto-search-filtered'],
  ['offer', STORIES.offer, 'proto-offer'],
  ['offer out of stock', STORIES.offerOutOfStock, 'proto-out-of-stock'],
  ['offer unavailable', STORIES.offerUnavailable, 'proto-unavailable'],
  ['offer eta unknown', STORIES.offerEtaUnknown, 'proto-eta-unknown'],
];

const protoNav = (currentStory) => `
  <div class="proto">
    <b>low-fi prototype</b><span>no business logic · no backend · spec artifact</span>
    ${PROTO_STATES.map(
      ([label, id, anchor]) =>
        `<a href="#" id="${anchor}" data-go="${id}"${currentStory === id ? ' aria-current="page"' : ''}>${label}</a>`,
    ).join('')}
  </div>`;

const page = ({ header, head, body, currentStory, note, layout }) => `
  ${appHeader(header)}
  ${protoNav(currentStory)}
  <main${layout ? ` class="${layout}"` : ''}>${head || ''}${body}<p class="note">${esc(note)}</p></main>`;

export {
  STORIES,
  esc,
  pln,
  assume,
  go,
  mount,
  button,
  link,
  plainLink,
  checkbox,
  radio,
  stepper,
  badge,
  stars,
  appHeader,
  breadcrumb,
  categoryTiles,
  productTile,
  carousel,
  facetGroup,
  resultRow,
  priceBlock,
  etaLine,
  payLine,
  sellerLine,
  gallery,
  paramsTable,
  page,
  protoNav,
};
