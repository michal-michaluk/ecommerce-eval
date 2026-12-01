# 09 — DeliveryMethodsPolicy (decision — interface plus a fixture)

**Role:** **Automated decision**, specified as a pluggable interface with a configured fixture — the basket's D16/D58
pattern, taken for this slice by **D4** (only the delivery half survives, **D10**). It answers one question per offered
delivery method: *can it carry this checkout's content to this destination?* — `feasible`, or `excluded` **with a reason**
that element 01 renders on the row and element 11 puts on the wire. The delivery **catalogue** is element 04's
([04-delivery-method.md](04-delivery-method.md)): this element never adds, removes, renames or prices a method, and it never
sees a `Money`.

**Provenance:** board policy `delivery methods policy` in lane `checkout process`, read by the command `delivery method
options` beside it (`docs/raw/ecommerce-eventstorming.jpg`); `SRT 78` "delivery methods may depend as well on content of the
basket"; `SRT 79` "it will not work if you have wash machine or refrigerator in the basket because it basically will not
fit" — the concrete rule **no material can compute** (**Q10**, still open); `SRT 81` "those policies … may be quite complex
… to implement fully", which is why a rule is a plug point here and not a formula; `SRT 88` "you pick delivery method which
is feasible for that content of the order of the basket", the same decision read by the guard (element 10). With **D3**
there is no carrier and no pickup-point integration, so a configured catalogue plus this decision is the whole delivery
capability.

## Interface

```text
DeliveryMethodsPolicy.decide(request) → MethodVerdicts

request = { catalogue: [ Method ],                          # element 04's offered entries, in configured order (D3)
            content:   [ ContentLine ],                     # the accepted handover's selection (D32, D35)
            requested: { methodCode, location } | none }    # the customer's choice, when one is made (D21)

Method      = { methodCode,                                 # element 04 `code` — opaque, stable (04 RULE-1)
                place: point | address,                     # element 04 `kind`, under this decision's own name (04 §One shape)
                enabled,                                    # element 04 `enabled` — RULE-7
                eligibility: { content: [ contentFact ] } } # element 04 `eligibility` — "facts element 09 may read" (04 RULE-5)

ContentLine = { offerId, seller, quantity, availability,  # the handover line minus its three amounts (D16), unread here
                contentFacts }                               # what this line states about itself: fact → satisfied? (M3, D57)

Location    = { kind: point | address, pointId | none }      # element 11 §2: an ADDRESS choice carries no address

MethodVerdicts = [ { methodCode, feasible, reason: <code> | null } ]
```

- **One row per offered entry, in the catalogue's order** — the policy labels the list and never removes an offered entry
  from it, and element 11 §1's `deliveryOptions[]` is exactly these rows plus each entry's `name` and `price`. An excluded row
  stays visible with its reason; the customer reads the refusal on the method it applies to (element 01 VIEW-7, D19 #2).
- **One extra row only when the requested code is not offered**: that code is appended **last**, so the answer always
  carries the method element 11 §2 is being asked about.
- **`enabled` is read, and it never produces a row of its own.** Element 04's `Methods()` answers the enabled entries only,
  and 04 RULE-7 makes a switched-off code the *same* refusal as an unknown one; so an `enabled: false` entry supplies no row
  and a choice naming it lands on `METHOD_UNKNOWN` (I7). One code for one situation, no second state to render.
- `requested.location` carries the destination **kind** and the `pointId` only: for an `address` method the street address
  is the recipient's, filled in at composition (element 11 §2, element 05 RULE-6), so the policy never sees an `Address`.
- No `Money` in or out (D16): feasibility is never a function of what a method costs.
- `offerId`, `seller`, `quantity`, `availability` travel because the content summary **is** the handover's line; no rule
  below reads them today, and a content rule may read any of them once Q10 is answered. `availability` never decides a
  verdict: a blocked row does not cross a handover at all (basket HAND-1, `Availability.blocksHandover()`).
- **`contentFacts` carries only what the line states** (D57): a fact the line satisfies travels `true`, a fact it rules out
  travels `false`, and an **absent** key is a fact the line says nothing about — never an unmet one. That is what makes M3's
  comparison a comparison: a line stating no fact cannot trigger M3, so v1 stays correct while v2 is selected per line.
  Every line a handover carries today states none, because no material carries a size, a weight or a category (Q10).

## Decision — rule table (first match wins, in this order)

| Rule | Condition | Verdict | Reason | Authority |
|---|---|---|---|---|
| **M1** | the **requested** `methodCode` is not among the offered entries — absent, retired, or configured `enabled: false` | excluded (that one appended row) | `METHOD_UNKNOWN` | 04 RULE-7 (which states that element 09 answers this refusal), element 11 §2 `422 DELIVERY_METHOD_UNKNOWN` |
| **M2** | a **configured exclusion** exists for this method (the fixture, §The fixture — this is today's implementation, D4) | excluded | `CONTENT_NOT_ELIGIBLE` | D4 (configured rules, no carrier); `SRT 79` |
| **M3** | the entry declares content facts it admits (`eligibility.content ≠ []`) and a content line does not satisfy them (**Q10 open** — the rule itself is unwritten) | excluded | `CONTENT_NOT_ELIGIBLE` | `SRT 79`, 04 §Eligibility inputs, 04 RULE-5 |
| **M4** | the row **is the requested method** and the destination disagrees: `location` is `none`, its `kind` differs from the entry's `place`, or the entry's `place` is `point` and no `pointId` is carried | excluded | `LOCATION_REQUIRED` | 04 RULE-3, fulfilment `DeliveryLocation.java:13-22`, element 11 §2 `422 DELIVERY_LOCATION_MISSING` |
| **M5** | otherwise | feasible | `null` | default — the honest answer while no rule excludes anything (04 §Q10) |

Order and rationale, each step deliberate:

1. **M1 first** — a code the configuration does not offer is not a method: no content and no destination can make it
   feasible, and it is the refusal element 11 §2 answers before anything is stored.
2. **M2 before M3** — configuration decides before a rule does, which is what D4's fixture means while the rule does not
   exist (I9). The fixture can only ever say "this content does not belong in this method"; it can never resurrect or
   invent a method (M1 precedes it).
3. **M3 last of the content rules** — it is the plug point, reachable only once the fact it compares exists (I12).
4. **M4 before M5, scoped to the requested row only** — the destination belongs to a choice. Rendering the list before
   anything is chosen must not grey out every point method for want of a point; on the chosen method a missing,
   wrong-kind or point-less destination is excluded (I2–I6).

## Reason codes — this decision's vocabulary and its wire spelling

| Code | Meaning | Wire spelling | Fixable by the customer |
|---|---|---|---|
| `CONTENT_NOT_ELIGIBLE` | the method cannot carry the content (the washing-machine case, `SRT 79`) — the **reserved** code; the rule that produces it is Q10 | the row's `reason` in `deliveryOptions[]` (element 11 §1) and the confirm's `DELIVERY_METHOD_NOT_FEASIBLE` (element 11 §2/§4), string `CONTENT_NOT_ELIGIBLE`; element 01 VIEW-7 renders `nie mieści się w punkcie odbioru` (D19 #2) | only by another method or other content |
| `METHOD_UNKNOWN` | the requested code is not offered — retired between render and confirm, or switched off | `422 DELIVERY_METHOD_UNKNOWN` (element 11 §2), never stored | no — the list must be re-read |
| `LOCATION_REQUIRED` | the chosen method's destination is missing, of the wrong kind, or a point method without a `pointId` | `422 DELIVERY_LOCATION_MISSING` (element 11 §2), never stored | yes — choose a point or an address |

- These are the decisions; the strings and statuses above are element 11's, adopted verbatim so no client maps two
  vocabularies. `CONTENT_NOT_ELIGIBLE` is the only value the *option row* can carry today, because it is the only exclusion
  a rule can produce (M2/M3); the other two answer the *choice* and never reach a row.
- The row-level reason is a plain string beside `feasible`, not an object: no row is named in a reasons array the way the
  basket's `BLOCKED_BY_ITEMS` names offers (element 11 §Guard reason codes makes the same distinction).

## The fixture — today's implementation

`FixtureDeliveryMethodsPolicy` is the only adapter of the port in this increment (D4, D10). It reads **exactly one**
configuration block and nothing else:

```text
checkout.delivery.policy.fixture:
  <methodCode>: excluded:CONTENT_NOT_ELIGIBLE
```

1. One optional entry per **offered** `methodCode`; an entry naming a code the catalogue does not offer is ignored, because
   M1 already answers for it.
2. The only admitted value is `excluded:CONTENT_NOT_ELIGIBLE`. `feasible` needs no entry (M5 is the default), and the other
   two codes are computed by M1/M4 — configuring one fails at bean creation, never silently on a render.
3. **No entry ⇒ M3/M4/M5 decide.** The shipped configuration carries **no entry at all**, so with the catalogue's own
   `eligibility.content: []` every offered method is `feasible`: element 11's scenario register records that
   `422 DELIVERY_METHOD_NOT_FEASIBLE` "needs a configured `excluded` verdict, i.e. a deployment whose policy excludes a method"
   (`11-checkout-http-api.md` §What the scenario proves), and element 04 §Q10 recommends exactly that. The fixture is how
   D4's shape is proved and how the reserved code is exercised **before** the rule exists (I9), not a claim that the increment
   ships an excluded method.
4. The fixture reads **no content, no location and no price** — a per-method constant table. Everything M1–M5 needs beyond
   it comes from element 04's catalogue and the request.

## Parameter and value-object origins

| Value object | Values | Origin | Source |
|---|---|---|---|
| `Method` | methodCode, kind, enabled, `eligibility.content` | Configuration | element 04's entry: `code`, `kind`, `enabled`, `eligibility` (04 §Fields, D3) |
| fixture exclusion | `excluded:CONTENT_NOT_ELIGIBLE` per method | Configuration | `checkout.delivery.policy.fixture` |
| `ContentLine` | offerId, seller, quantity, availability, `contentFacts` | Business concept | the handover payload, `kernel/Handover.java:82` — the three amounts are dropped (D16); `contentFacts` is stated by the line itself and is empty on every line a handover carries (D57) |
| `contentFact` | absent on the wire today, carried by `contentFacts` | Business concept | no material carries size, weight or category (04 §Eligibility inputs, Q10); a line that states one is the v2 selector |
| `requested.methodCode`, `requested.location` | the choice | Business concept | element 04's choice, held by element 03 (`CheckoutProcess`, D21) |
| `MethodVerdicts` | feasible, reason | Derived | this element |

## Variants and configurations

| Variant | Selected by | Rules | Configuration source |
|---|---|---|---|
| **v1 no content restriction** — the only variant shipped | the entry declares `eligibility.content: []` and the fixture has no entry | M1, M2, M4, M5 (M3 matches nothing) | element 04's catalogue |
| **v2 content admission** — deferred, Q10 | a line carries a content fact, and the entry declares the facts it admits | M1–M5 with M3 live | the fact where the product is known (catalogue/offer side, carried per line); the admission in element 04's `eligibility`; the fixture's `CONTENT_NOT_ELIGIBLE` entries removed then |

Fallback: v2 is selected per line, not per deployment — a line without a content fact simply cannot trigger M3, so v1 stays
correct and no selector value can leave a method unjudged. Selection is deterministic (the ordered rule table) and the two
variants cannot both decide a row: M2 answers before M3.

## Determinism

- Same request ⇒ same `MethodVerdicts`: same rows, same order, same codes. Testable as an equality of two calls on one
  request (the basket's I-scenario discipline).
- No clock, no randomness, no I/O, no catalogue repository read and no price lookup: the request carries everything
  (§Interface). Element 10's guard and element 01's render can therefore recompute the same verdict.
- Row order is the catalogue's configured order plus the appended unknown row — never a map's iteration order and never
  "feasible first".

## Interface scenarios

Sample configuration used by the rows below — element 04's catalogue: its two shipped entries plus its two fixture-only rows; I7 is
the same set with `COURIER` switched off and nothing else changed:

| methodCode | `place` | `enabled` | `eligibility.content` | fixture entry |
|---|---|---|---|---|
| `ALLEGRO_ONE_BOX` | `point` | true | `[]` | — |
| `COURIER` | `address` | true | `[]` | — |
| `PUNKT_ODBIORU` | `point` | true | `[]` | — |
| `AUTOMAT_PACZKOWY` | `point` | true | `[]` | — |

These four are the only codes in this increment (element 04 §Instance B — two shipped, two fixture-only); a scenario that needed
another would have it declared there first.

Content `C-A` = two lines, `OF-1001` and `OF-1002`, one unit each, both `available`. Locations: `L-point` = `{kind: point,
pointId: "POINT-WRO-001"}`; `L-point-no-id` = `{kind: point, pointId: none}`; `L-address` = `{kind: address, pointId: none}`.

| # | configuration | content | requested | expected verdicts |
|---|---|---|---|---|
| I1 | sample | `C-A` | `{ALLEGRO_ONE_BOX, L-point}` | all four offered methods `feasible`, `reason: null` |
| I2 | sample | `C-A` | `{ALLEGRO_ONE_BOX, none}` | `ALLEGRO_ONE_BOX` **excluded `LOCATION_REQUIRED`**; the other three feasible — a method the customer did not choose is never judged on a destination |
| I3 | sample | `C-A` | `{ALLEGRO_ONE_BOX, L-address}` | `ALLEGRO_ONE_BOX` **excluded `LOCATION_REQUIRED`** — kind disagrees |
| I4 | sample | `C-A` | `{ALLEGRO_ONE_BOX, L-point-no-id}` | `ALLEGRO_ONE_BOX` **excluded `LOCATION_REQUIRED`** — a point method without a `pointId` (element 11 §2 answers `DELIVERY_LOCATION_MISSING`) |
| I5 | sample | `C-A` | `{COURIER, L-address}` | `COURIER` feasible — an address choice needs no `pointId` and its street address is the recipient's (element 05 RULE-6) |
| I6 | sample | `C-A` | `{COURIER, L-point}` | `COURIER` **excluded `LOCATION_REQUIRED`** — a point cannot stand in for an address method |
| I7 | sample with `COURIER` `enabled: false` | `C-A` | `{COURIER, L-address}` | three offered rows (`ALLEGRO_ONE_BOX`, `PUNKT_ODBIORU`, `AUTOMAT_PACZKOWY`), then `COURIER` **excluded `METHOD_UNKNOWN`** appended last — a switched-off code is refused as unknown, never silently mapped, and never under a second code (04 RULE-7) |
| I8 | sample | `C-A` | `{INPOST_LOCKER, L-point}` | four offered rows as I1, then `INPOST_LOCKER` **excluded `METHOD_UNKNOWN`** appended last |
| I9 | sample, fixture `AUTOMAT_PACZKOWY: excluded:CONTENT_NOT_ELIGIBLE` | `C-A` | `{AUTOMAT_PACZKOWY, L-point}` | `AUTOMAT_PACZKOWY` **excluded `CONTENT_NOT_ELIGIBLE`** (M2), the other three feasible — the reserved code exercised without a product fact, and the row element 01 VIEW-7 greys. Not shipped (04 §Q10, element 11 §What the scenario proves) |
| I10 | sample | `[]` | `none` | the four offered methods `feasible` — empty content excludes nothing; the missing content never reaches this decision (basket HAND-1 refuses it before the handover) |
| I11 | `[]` | `C-A` | `{ALLEGRO_ONE_BOX, L-point}` | a single row: `ALLEGRO_ONE_BOX` **excluded `METHOD_UNKNOWN`** — nothing configured is offerable, which is the fail-closed direction |
| I12 | sample, **no** fixture entry, entry `ALLEGRO_ONE_BOX` declares `eligibility.content: [fitsPoint]` | `C-A` where `OF-1002` states `fitsPoint: false` (the washing machine) | `{ALLEGRO_ONE_BOX, L-point}` | `ALLEGRO_ONE_BOX` **excluded `CONTENT_NOT_ELIGIBLE`** via M3 — the v2 variant's row, reachable only from a line that states the fact (`contentFacts`, D57); no handover carries one until Q10 gives the fact (`Handover.java:82-105` carries none, and the offer snapshot carries no dimension) |
| I13 | sample, **no** fixture entry, entry `ALLEGRO_ONE_BOX` declares `eligibility.content: [fitsPoint]` | `C-A`, both lines stating no fact | `{ALLEGRO_ONE_BOX, L-point}` | all four offered methods `feasible` — a declared fact no line mentions excludes nothing, which is the guarantee that keeps v1 correct and is why declaring a fact costs nothing until a product-side rule supplies it (D57) |

## Open questions

| ID | Question | Recommendation |
|---|---|---|
| Q9.1 (**the open Q10**, not resolvable by invention) | What makes content ineligible for a point method (`SRT 79`)? No material carries size, weight or category: `selection[]` has `offerId/seller/quantity/availability/prices` (`kernel/Handover.java:82`), the offer snapshot `seller/title/picture/price` (`basket/OfferRecord.java:61`), and the capture transcribes no such field (`checkout.json` `notPresent`) | **Element 04 §Q10's recommendation stands for this increment** — ship `eligibility.content: []` and let every offered method answer `feasible`; a made-up dimension would be a business rule nobody owns. When Q10 is answered, **one** placement: the *fact* is computed where the product is known (the catalogue/offer side) and carried per line — a handover `Line` component, which makes the digest form `v4` (`Handover.java:61`) — and the *admission* is the entry's declared `eligibility.content` here, read by M3. No threshold lives in this element (04 Recommendation 3) |
| Q9.2 | Must an excluded method stay in the rendered list, or may element 01 hide it? | **Stay, greyed, with its reason** — the prototype's `Automat paczkowy` row is exactly that (element 01 VIEW-7, D19 #1–#2), and a hidden method cannot explain why it is missing |

## Recommendations

1. **Build M1 and M4 first, M5 answers the rest** — they are computable today from element 04's catalogue and the choice, and
   they give the options list (I1) and the choice refusals (I2–I8) without any product attribute.
2. **Keep the fixture to content exclusions only** (M2) and delete each entry once M3's rule lands (I9 → I12); a fixture that
   could also exclude on destination would contradict a rule that already knows the destination (M4).
3. **Never merge price into a verdict** — element 01 renders the price from element 04's catalogue and the verdict from here,
   side by side (D16). A `Money` in this type would put the delivery price in two places.
4. **Reserve `CONTENT_NOT_ELIGIBLE` now** — element 01's row text (D19 #2) and element 11's `deliveryOptions[].reason` can
   both be built before the rule exists, and the wash-machine case then becomes a configuration line, not a code change.
