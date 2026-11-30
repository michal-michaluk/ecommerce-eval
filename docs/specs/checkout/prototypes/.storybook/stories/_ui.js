// Shared low-fi markup for the checkout prototype (spec element 01 — Dostawa i płatność, element 02 — order placed).
// No business logic: the story file holds the material constants once, each story hands the renderer its own view state
// (spread copies wherever a field differs) and nothing mutates them; this module renders and navigates only.

const CSS = `
  :root { --ink:#1b1f24; --muted:#5c6672; --line:#d8dee6; --bg:#eef0f3; --orange:#d9501a; --accent:#1a5fd4; --bad:#b3261e; --warn:#8a5a00 }
  * { box-sizing:border-box }
  body { margin:0; font:14px/1.45 -apple-system,Segoe UI,Roboto,sans-serif; color:var(--ink); background:var(--bg) }
  header.top { padding:11px 18px; background:#fff; border-bottom:1px solid var(--line) }
  .mark { font-size:13px; color:var(--muted) }
  .proto { display:flex; gap:14px; align-items:center; flex-wrap:wrap; padding:6px 18px; background:#fffbe8; border-bottom:1px dashed #d9c88a; font-size:12px }
  .proto b { color:var(--warn); text-transform:uppercase; letter-spacing:.04em }
  .proto a { color:var(--ink); text-decoration:none; border-bottom:1px dotted var(--muted) }
  main { padding:18px 18px 30px; max-width:1060px; margin:0 auto; display:grid; gap:18px }
  main.two { grid-template-columns:1fr 320px; align-items:start }
  main.single { max-width:760px }
  .page-title { font-size:24px; font-weight:500; margin:6px 0 2px; grid-column:1/-1 }
  .card { background:#fff; border:1px solid var(--line); border-radius:4px; padding:16px }
  .card > h2 { font-size:15px; font-weight:600; margin:0 0 12px }
  .col { display:grid; gap:16px }
  .muted { color:var(--muted) }
  .who { display:grid; gap:1px; margin:0 0 12px }
  .who .name { font-weight:600 }
  button { font:inherit; cursor:pointer; border-radius:3px }
  button.primary { padding:9px 16px; background:var(--orange); color:#fff; border:1px solid var(--orange); text-transform:uppercase; letter-spacing:.03em; font-size:12px; font-weight:600 }
  button.ghost { padding:7px 12px; background:#fff; color:var(--accent); border:1px solid color-mix(in srgb, var(--accent) 32%, #fff); text-transform:uppercase; letter-spacing:.03em; font-size:12px; font-weight:600 }
  button[disabled] { background:#e9eaec; border-color:#e9eaec; color:#8b929b; cursor:not-allowed }
  a.link { color:var(--accent); text-decoration:none; font-size:13px }
  a.link:hover { text-decoration:underline }
  .inv { margin-top:14px; padding-top:12px; border-top:1px solid var(--line); display:grid; gap:6px }
  .inv .q { font-size:13px; font-weight:600 }
  .help { font-size:11px; color:var(--muted); max-width:540px }
  .ship-head { display:flex; gap:12px; align-items:baseline; flex-wrap:wrap }
  .ship-head .label { font-weight:600 }
  .ship-head .total { margin-left:auto; font-weight:600 }
  .thumbs { display:flex; gap:8px; margin:12px 0 }
  .thumb { width:56px; height:56px; border:1px dashed var(--line); border-radius:4px; display:grid; place-items:center; font-size:10px; line-height:1.15; color:var(--muted); text-align:center }
  .banner { display:flex; gap:10px; align-items:center; margin:14px 0 6px; padding:10px 12px; background:color-mix(in srgb, var(--accent) 6%, #fff); border:1px solid color-mix(in srgb, var(--accent) 16%, #fff); border-radius:4px; font-size:13px }
  .sub { font-size:13px; font-weight:600; margin:20px 0 8px }
  .chosen { display:grid; gap:2px; font-size:13px }
  .chosen .m { color:var(--muted) }
  .chosen .promise { font-size:12px }
  .point { display:grid; gap:1px; margin-top:6px; font-size:12px; color:var(--muted) }
  .price { text-align:right; font-size:13px; white-space:nowrap }
  .struck { text-decoration:line-through; color:var(--muted) }
  .smart { font-size:10px; font-weight:700; color:var(--accent); border:1px solid var(--accent); border-radius:2px; padding:0 3px; margin-right:4px; letter-spacing:.03em }
  .more { display:inline-block; margin-top:10px; font-size:12px; font-weight:600; letter-spacing:.03em; text-transform:uppercase; color:var(--accent); text-decoration:none }
  .notes { display:flex; gap:10px; align-items:center; margin-top:16px; padding-top:14px; border-top:1px solid var(--line); font-size:13px; color:var(--muted) }
  .notes > :last-child { margin-left:auto }
  .opt { display:grid; grid-template-columns:18px 1fr auto; gap:10px; align-items:start; padding:12px; border:1px solid var(--line); border-radius:4px; margin-bottom:8px; cursor:pointer; font-size:13px }
  .opt.chosen { border-color:var(--accent); background:color-mix(in srgb, var(--accent) 5%, #fff) }
  .opt.chosen-static { grid-template-columns:1fr auto; cursor:default; align-items:start }
  .opt.off { cursor:not-allowed; background:#fafbfc }
  .opt.off .who-opt, .opt.off .price { opacity:.55 }
  input[type=radio], input[type=checkbox] { width:16px; height:16px; margin:1px 0 0; accent-color:var(--accent) }
  .check { display:inline-flex; gap:8px; align-items:center; font-size:13px; cursor:pointer }
  .opt .name { font-weight:600 }
  .why { display:block; color:var(--bad); font-size:12px; margin-top:4px }
  aside.sum { display:grid; gap:14px; align-content:start; position:sticky; top:18px }
  aside.sum h2 { font-size:17px; margin:0 0 14px }
  .line { display:flex; justify-content:space-between; gap:10px; padding:4px 0; font-size:13px }
  .line.total { border-top:1px solid var(--line); margin-top:8px; padding-top:12px; font-size:16px; font-weight:600 }
  .line.savings { color:var(--muted); font-size:12px }
  aside.sum button.primary { width:100%; margin-top:14px; padding:12px; font-size:14px }
  .reasons { margin-top:14px; padding:12px; border:1px solid #f0c2c0; background:#fdf5f5; border-radius:4px; font-size:12px }
  .reasons b { display:block; color:var(--bad); margin-bottom:6px }
  .reasons ul { margin:0; padding-left:16px; display:grid; gap:5px }
  .reasons li span { color:var(--muted) }
  .reasons p { margin:8px 0 0; color:var(--muted) }
  .notice { display:grid; gap:4px; margin:0 0 14px; padding:10px 12px; border:1px solid color-mix(in srgb, var(--warn) 22%, #fff); background:#fdf8ec; border-radius:4px; font-size:13px }
  .notice .delta { font-size:12px; color:var(--muted) }
  .notice.done { border-color:color-mix(in srgb, var(--accent) 26%, #fff); background:color-mix(in srgb, var(--accent) 6%, #fff); color:var(--accent) }
  .fields { display:grid; grid-template-columns:1fr 1fr; gap:12px }
  .field { display:grid; gap:4px; font-size:11px; color:var(--muted) }
  .field.wide { grid-column:1/-1 }
  .field input { font:inherit; font-size:13px; padding:7px 9px; border:1px solid var(--line); border-radius:3px; color:var(--ink) }
  .actions { display:flex; gap:14px; align-items:center; margin-top:16px }
  dl.kv { display:grid; grid-template-columns:auto 1fr; gap:7px 16px; margin:0; font-size:13px }
  dl.kv dt { color:var(--muted) }
  dl.kv dd { margin:0 }
  .next { margin:0; padding-left:18px; display:grid; gap:6px; font-size:13px }
`;

const STORIES = {
  default: 'checkout-default--default',
  options: 'checkout-delivery-options--default',
  recipient: 'checkout-recipient-edit--default',
  priceChanged: 'checkout-price-changed--default',
  blocked: 'checkout-blocked--default',
  placed: 'checkout-placed--default',
  duplicate: 'checkout-duplicate--default',
};

const esc = (s) =>
  String(s).replace(/[&<>"]/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' })[c]);

// PLN, 2 decimals, pl-PL format (spec index.md §Properties).
const pln = (amount) => new Intl.NumberFormat('pl-PL', { style: 'currency', currency: 'PLN' }).format(amount);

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

function button({ id = '', label, go: target, tone, disabled }) {
  const attrs = [id && `id="${id}"`, tone && `class="${tone}"`, disabled && 'disabled', !disabled && target && `data-go="${target}"`]
    .filter(Boolean)
    .join(' ');
  return `<button ${attrs}>${esc(label)}</button>`;
}

const link = (label, target, id = '') => `<a class="link" href="#" ${id ? `id="${id}"` : ''} data-go="${target}">${esc(label)}</a>`;

const checkbox = ({ id = '', label, checked }) =>
  `<label class="check"><input type="checkbox" ${id ? `id="${id}"` : ''} ${checked ? 'checked' : ''}><span>${esc(label)}</span></label>`;

const field = ({ label, value = '', wide }) =>
  `<label class="field${wide ? ' wide' : ''}"><span>${esc(label)}</span><input value="${esc(value)}"></label>`;

const priceStruck = (p) => `<span class="struck">${pln(p.before)}</span> <b>${pln(p.after)}</b>`;

const smartPrice = (p) => `<span class="struck">${pln(p.before)}</span><br><span class="smart">SMART</span><b>${pln(p.after)}</b>`;

// A method row carries the struck list price only where the capture strikes it (the One Box row); every other row
// shows its configured charged price and no badge.
const rowPrice = (p) => (p.before === undefined ? `<b>${pln(p.after)}</b>` : smartPrice(p));

// Element 01 — recipient card: the saved recipient, or the state the guard refuses on (checkout-blocked).
const recipientCard = (r) => `
  <section class="card">
    <h2>${esc(r.heading)}</h2>
    <div class="who">
      <span class="name">${esc(r.name)}</span>
      ${r.addressLines.map((l) => `<span>${esc(l)}</span>`).join('')}
      ${r.phone ? `<span>${esc(r.phone)}</span>` : `<span class="muted">${esc(r.phoneMissing)}</span>`}
    </div>
    ${r.phone ? '' : `<p class="why" id="reason-phone">${esc(r.phoneReason)}</p>`}
    ${button({ id: 'change-address', label: r.change, tone: 'ghost', go: STORIES.recipient })}
    <div class="inv">
      <span class="q">${esc(r.invoice.question)}</span>
      ${checkbox({ id: 'toggle-invoice', label: r.invoice.label, checked: r.invoice.checked })}
      ${
        r.invoice.checked && r.invoice.nip
          ? `<div class="who"><span>NIP ${esc(r.invoice.nip)}</span><span>${esc(r.invoice.company)}</span></div>`
          : ''
      }
      ${
        r.invoice.checked && !r.invoice.nip
          ? `<div class="who"><span class="muted">${esc(r.invoice.nipMissing)}</span></div><p class="why" id="reason-nip">${esc(
              r.invoice.nipReason,
            )}</p>`
          : ''
      }
      <span class="help">${esc(r.invoice.helper)}</span>
    </div>
  </section>`;

const recipientForm = (r) => `
  <section class="card">
    <h2>${esc(r.heading)}</h2>
    <div class="fields">
      ${field({ label: r.fields.name, value: r.name, wide: true })}
      ${field({ label: r.fields.street, value: r.addressLines[0], wide: true })}
      ${field({ label: r.fields.postalCode, value: '54-621' })}
      ${field({ label: r.fields.city, value: 'Wrocław' })}
      ${field({ label: r.fields.phone, value: r.phone, wide: true })}
    </div>
    <div class="inv">
      <span class="q">${esc(r.invoice.question)}</span>
      ${checkbox({ id: 'toggle-invoice', label: r.invoice.label, checked: true })}
      <div class="fields">
        ${field({ label: r.fields.nip })}
        ${field({ label: r.fields.company })}
      </div>
      <span class="help">${esc(r.invoice.helper)}</span>
    </div>
    <div class="actions">
      ${button({ id: 'save-recipient', label: r.save, tone: 'primary', go: STORIES.default })}
      ${button({ id: 'cancel-recipient', label: r.cancel, tone: 'ghost', go: STORIES.default })}
    </div>
  </section>`;

const chosenMethod = (c) => `
  <div class="opt chosen-static">
    <div class="chosen">
      <span class="m">${esc(c.method)}</span>
      <span class="name">${esc(c.pointName)} ${esc(c.pointAddress)}</span>
      <span class="promise"><b>${esc(c.promise)}</b></span>
      <span class="point">
        <span>${esc(c.distance)}</span>
        <span>${esc(c.description)}</span>
        <span>${esc(c.hours)}</span>
      </span>
      <span><a class="link" href="#" id="change-point" data-go="${STORIES.options}">${esc(c.change)}</a></span>
    </div>
    <span class="price">${smartPrice(c.price)}</span>
  </div>`;

const optionRow = (o) => `
  <label class="opt${o.chosen ? ' chosen' : ''}${o.disabled ? ' off' : ''}"${o.go && !o.disabled ? ` id="${o.id}" data-go="${o.go}"` : o.id ? ` id="${o.id}"` : ''}>
    <input type="radio" name="delivery-method" ${o.chosen ? 'checked' : ''} ${o.disabled ? 'disabled' : ''}>
    <span class="who-opt">
      <span class="name">${esc(o.name)}</span>
      ${o.method ? `<span class="muted">${esc(o.method)}</span>` : ''}
      <span class="point">${esc(o.detail)}</span>
      <span class="promise">${esc(o.promise)}</span>
      ${o.disabled ? `<span class="why" id="reason-method">${esc(o.reason)}</span>` : ''}
    </span>
    <span class="price">${rowPrice(o.price)}</span>
  </label>`;

// Element 01 — the single `Przesyłka 1 z 1` card: header, thumbnails, detail link, delivery banner, the chosen
// method or the expanded list, and the purchase notes.
const shipmentCard = (d) => `
  <section class="card">
    <div class="ship-head">
      <span class="label">${esc(d.label)}</span>
      <span class="total">${pln(d.total)}</span>
    </div>
    <p class="muted">${esc(d.itemCount)} od ${esc(d.seller)} · ${esc(d.sellerKind)}</p>
    ${d.notice ? `<div class="notice"><span>${esc(d.notice.text)}</span><span class="delta">${d.notice.detail}</span></div>` : ''}
    <div class="thumbs">${'<div class="thumb">zdjęcie<br>produktu</div>'.repeat(d.thumbnails)}</div>
    <a class="link" href="#">${esc(d.expand)}</a>
    ${d.methods ? '' : `<div class="banner"><span>${esc(d.banner)}</span>${link(d.bannerAction, STORIES.options, 'delivery-banner')}</div>`}
    <p class="sub">${esc(d.heading)}</p>
    ${
      d.chosen
        ? chosenMethod(d.chosen)
        : d.methods
          ? ''
          : `<p class="muted">${esc(d.none)}</p><p class="why" id="reason-delivery">${esc(d.noneReason)}</p>`
    }
    ${d.methods ? `<div class="methods">${d.methods.map(optionRow).join('')}</div>` : ''}
    <a class="more" href="#" id="${d.methods ? 'fewer-methods' : 'more-methods'}" data-go="${STORIES[d.methods ? 'default' : 'options']}">${
      d.methods ? d.fewer : d.more
    }</a>
    <div class="notes"><span>${esc(d.notes.label)}</span><span>${button({ label: d.notes.action, tone: 'ghost' })}</span></div>
  </section>`;

// Element 01 — the sticky summary: product value, struck delivery, total, savings, the guarded primary action and,
// in the blocked state, the reasons that tie the refusal to the section that causes it.
const summary = (s) => `
  <aside class="sum">
    <section class="card">
      <h2>${esc(s.heading)}</h2>
      <div class="line"><span>${esc(s.productValueLabel)}</span><b>${pln(s.productValue)}</b></div>
      <div class="line"><span>${esc(s.deliveryLabel)}</span><span>${s.delivery ? priceStruck(s.delivery) : '—'}</span></div>
      <div class="line total"><span>${esc(s.totalLabel)}</span><b>${s.total ? pln(s.total) : '—'}</b></div>
      ${s.savings ? `<div class="line savings"><span>${esc(s.savingsLabel)} ${pln(s.savings)}</span></div>` : ''}
      ${
        s.reasons
          ? `<div class="reasons"><b>${esc(s.reasons.heading)}</b><ul>${s.reasons.items
              .map((r) => `<li>${esc(r.reason)} <span>— ${esc(r.section)}</span></li>`)
              .join('')}</ul><p>${esc(s.reasons.footer)}</p></div>`
          : ''
      }
      ${button({ id: 'confirm', label: s.primary.label, tone: 'primary', disabled: s.primary.disabled, go: STORIES.placed })}
    </section>
  </aside>`;

// Prototype chrome only (never app chrome): a view-1 state that a page control cannot reach is switched from here,
// because switching a state is not an action of the view — it is a prototype affordance and is labelled as one.
const protoNav = (links) => `
  <div class="proto">
    <b>low-fi prototype</b><span>no business logic · no backend · spec artifact</span>
    ${links
      .map(([label, id, anchor]) => `<a href="#" id="${anchor}" data-go="${id}">${esc(label)}</a>`)
      .join('')}
  </div>`;

const page = ({ body, title, layout, proto = [] }) => `
  <header class="top"><span class="mark">checkout</span></header>
  ${protoNav(proto)}
  <main class="${layout || 'two'}">${title ? `<h1 class="page-title">${esc(title)}</h1>` : ''}${body}</main>`;

export {
  STORIES,
  esc,
  pln,
  go,
  mount,
  button,
  link,
  checkbox,
  field,
  priceStruck,
  smartPrice,
  recipientCard,
  recipientForm,
  shipmentCard,
  summary,
  protoNav,
  page,
};
