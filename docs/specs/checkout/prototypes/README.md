# Checkout prototypes — low-fidelity gallery

Specification artifact for element **01 — `Dostawa i płatność`** and element **02 — order placed** of
[`../index.md`](../index.md). It carries **no business logic, no mock service and no backend**: the story file holds the
material constants once, each story hands the renderer its own view state, and the renderer owns no state.

```sh
cd docs/specs/checkout/prototypes/.storybook
npm run storybook                        # http://127.0.0.1:6013 (127.0.0.1 only)
npm run build-storybook                  # -> .storybook/storybook-static (gitignored), gate: 7 index entries
npm run verify                           # CDP quality gate + click-through flows, exit 0 only if all pass
npm run shots                            # one .png per story into ../shots/
```

`node_modules` holds its own install here (`package-lock.json` present); versions are the basket prototype's, pinned
exactly. The gate of record is `verify-storybook.frames.cjs`, copied from the basket gallery with the port changed and
eight further deltas, all documented in its header: frame-scoped root read, `index.json` as the story list, a step that
waits for its selector and destination (8 s ceilings) instead of sleeping 700 ms, hard failures on an empty gallery or a
missing flows file, the per-anchor coverage check described below, a flow that stops at its first missing selector, one
retry of a `net::ERR_*` transport failure (the static server resets a request under load, a content failure is never
retried), and a preview frame identified by the story id in its own URL, so the outgoing story can never answer for the
incoming one.

### Running the gates here

Both scripts default to `http://localhost:6013` and accept the URL as their first argument, so they run against whatever
serves the gallery:

```sh
npm run storybook                                                   # terminal 1: the dev server, port 6013
npm run verify                                                      # terminal 2
npm run shots

# or against the static build, which needs no dev server (the route used in this design pass, 6013 was down):
npm run build-storybook
python3 -m http.server 6021 --bind 127.0.0.1 --directory storybook-static &
node verify-storybook.frames.cjs http://127.0.0.1:6021 --flow flows.json
node shoot.cjs http://127.0.0.1:6021
```

The `6013` default is what the `package.json` scripts encode; the argument is what makes a run reproducible elsewhere.

## Stories — 7, one per meaningful state

| state | story id | register |
| --- | --- | --- |
| the screenshot verbatim | `checkout-default--default` | `checkout.json`, D17 |
| the method list expanded, one method refused | `checkout-delivery-options--default` | D3, D4 |
| the recipient card as a form, invoice branch open | `checkout-recipient-edit--default` | D14, D12 |
| a product price rose since it entered the basket | `checkout-price-changed--default` | basket D31, `CheckoutRepricing` |
| the guard refused: CTA disabled, three reasons | `checkout-blocked--default` | guarded action, seg 86–91 |
| the order exists, in fulfilment | `checkout-placed--default` | D13, D15, fulfilment 12 RULE-4 |
| the same confirm repeated, nothing created | `checkout-duplicate--default` | fulfilment 12 RULE-2, D13 |

Click-through chains live in [`flows.json`](.storybook/flows.json) and are executed by `npm run verify`. Screenshots of
every story are in [`shots/`](shots/) — durable, readable at 1280 px.

## Design tokens

- **No brand mark.** The header is a neutral strip carrying the word `checkout`; no wordmark, no logo, no imitation of
  one appears on any screen. `Allegro Delivery` and `Allegro One Box` stay because they are the delivery method names the
  capture transcribes — content, not identity.
- **One blue accent token**, `--accent` in `stories/_ui.js`, used for links, secondary action labels and their borders,
  the delivery banner, badges, the chosen state and form controls. Tints derive from it with `color-mix()`, so no second
  blue literal exists.
- **Orange is the action colour**, not the accent: `--orange` paints the `KUPUJĘ I PŁACĘ` call to action only.
- Grey page, white cards, dashed placeholders instead of product photos, no icon fonts.

## Truth rules this gallery obeys

- **Every label, figure and address the materials carry comes from `docs/raw/materials/checkout.json`.** Every value they
  do not carry is specified — numbered, enumerated — in [`../log.md`](../log.md) under **D19**, which accepted the whole
  set as normative and removed the `(assumption)` markers from screens and sources. D19 is the authority for `Kurier`,
  `Punkt odbioru`, the refusal text, the form labels, the blocked reasons, the duplicate notice and the
  rest of the twenty values; the story file cites it per state (`D19 #1–#3`, `#4–#6`, …).
- **Deliberately absent on every screen (D17)**: the capture's payment block, the discount block and the Smart! Monety
  card. The `Twój Smart! wygasa` upsell card is not rendered either: it sells a subscription, not a checkout state, and
  the `SMART` badge on the delivery price keeps the price story complete.
- **Money is PLN, `pl-PL`**, through the same `pln()` as the basket gallery. `162,92 + 0,00 = 162,92` and
  `oszczędzasz 10,49 = 10,49 struck − 0,00 charged`.
- **The blocked state carries no total**: with no delivery method chosen the delivery price and `Razem` are
  undetermined, so both render `—` and no order exists.
- The seven states are **two views at different moments**; the yellow strip is prototype chrome. It carries only the
  states that no control of the page itself reaches (price changed, blocked, duplicate confirm).

## Three documented deviations

1. Story ids cannot all be produced by Storybook's `title + export name` rule (all seven end in `--default`), so every
   story pins `parameters.__id` as a **string literal** — the static indexer reads `h.value.value`, so an identifier
   (`STORIES.default`) silently falls back to `toId(title, exportName)`.
2. In `checkout-delivery-options--default` the courier and pickup-point rows carry a radio but no target: a checkout with
   another method chosen would be an eighth state and the seven ids are fixed. Only the One Box row returns to
   `checkout-default--default`, the state it actually renders.
3. Two controls are rendering-only, because the state they reveal is not in the gallery: `Rozwiń szczegóły zakupu` (the
   capture shows the shipment collapsed; item details are behind a disclosure no story opens) and `DODAJ` beside
   `Uwagi do zakupu` (the note field's open state is not one of the seven).

## Coverage

`flows.json` is exhaustive, not a sample: 4 flows, **46 steps**. The gate enforces it — with `--flow` it enumerates every
`[data-go]` anchor the seven stories render and fails on any anchor that is not a step: **32 anchors, 32 wired steps, 0
uncovered**. Self-links (`checkout-default--default` → itself) are the only edges not rendered, and the strip renders no
link for the state it is showing.

## Values the prototype introduces (D19 — accepted as normative)

This table is a **copy for the prototype's readers**: [`../log.md`](../log.md) **D19** is the register and the authority
for every value below, and the story file cites the same numbering per state (`D19 #1–#3`, `#4–#6`, …). D19 removed the
`(assumption)` markers and kept the content: every string below is **specified** and appears in the prototype
(`docs/specs/checkout/prototypes/.storybook/stories/checkout.stories.js`) without a marker, because it is no longer an
assumption — it is the specified behaviour.

| # | screen | value |
| --- | --- | --- |
| 1 | delivery options | the rows `Kurier` (+ `na adres: Żwirki i Wigury 7/9`), `Punkt odbioru` (+ `Żwirki i Wigury 9 · 120 m od adresu`) and `Automat paczkowy`; `Kurier` is charged its configured `14,99 zł`, and the captured `10,49 zł → 0,00 zł (SMART)` belongs to the one-box row only — no other row carries that strike |
| 2 | delivery options | the refusal `nie mieści się w punkcie odbioru` |
| 3 | delivery options | the collapse control `POKAŻ MNIEJ METOD DOSTAW` |
| 4 | recipient edit | field labels `Imię i nazwisko`, `Ulica i numer`, `Kod pocztowy`, `Miasto`, `Telefon`, `NIP`, `Nazwa firmy` |
| 5 | recipient edit | actions `ZAPISZ`, `ANULUJ` |
| 6 | recipient edit | the invoice branch open with an empty NIP and company name |
| 7 | price changed | the notice `Cena produktu wzrosła od momentu dodania do koszyka.` |
| 8 | price changed | the new unit price `104,93 zł` — the old `97,93 zł` is not invented, it is derived: `162,92 − 64,99`, both from the materials, so `104,93 + 64,99 = 169,92` |
| 9 | blocked | reasons heading `Nie możemy złożyć zamówienia` |
| 10 | blocked | the reasons `wybierz metodę dostawy`, `podaj numer telefonu`, `uzupełnij NIP` |
| 11 | blocked | the section captions `Dostawa`, `Odbiorca przesyłki`, `Odbiorca przesyłki · faktura` (the `· faktura` suffix is invented) |
| 12 | blocked | the state lines `brak numeru telefonu`, `brak NIP-u i nazwy firmy`, `nie wybrano metody dostawy` |
| 13 | blocked | the closing line `Zamówienie nie zostało złożone.` |
| 14 | order placed | heading `Dziękujemy, zamówienie zostało złożone` |
| 15 | order placed | the order reference `CO-8b2e4f10` — D31's identity for this screen (the format `CO-<8hex>` is element 03's; element 03's own example is `CO-3f7a91c4` and element 11's wire example is `CO-7e21b9a4`) |
| 16 | order placed | the fulfilment processing id `OP-2026-0003` — D31's identity; `OP-2026-0001` is element 03's example and `OP-2026-0002` element 11's |
| 17 | order placed | field labels `Numer zamówienia`, `Realizacja`, `Dostawa`, `Odbiorca`, `Zapłacono`, and `stan` |
| 18 | order placed | the `Co dalej` items, verbatim: `Zamówienie trafiło do realizacji w magazynie.` · `Powiadomimy Cię, gdy paczka będzie gotowa do odbioru.` · `Nie możesz już dodać produktów — złożone zamówienie jest niezmienne.` |
| 19 | duplicate | the notice `Zamówienie zostało już złożone. Nie utworzyliśmy drugiego zamówienia.` |
| 20 | duplicate | the back action `WRÓĆ DO ZAMÓWIENIA` |

**D31 is applied to the artifact, not only to the spec:** the story's `ORDER` constant carries `B-5d09` / `CO-8b2e4f10` / `OP-2026-0003`, both order-placed shots were re-rendered from it, and no residual remains.

Scope note beside D17: the capture's `smartOffer` card (`Twój Smart! wygasa`, `59,90 zł`) is **not rendered** — it sells a
subscription rather than describing the checkout state, and the `SMART` badge on the delivery price carries the price fact
the card would explain. This is a prototype scope call, not content loss: `checkout.json` keeps transcribing the card.
