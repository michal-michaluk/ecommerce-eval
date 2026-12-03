# Ready for delivery — the decision table of element 08, as data

DT-08 is one question asked of one order: **may this parcel leave the warehouse yet?** The order answers with the state it is
in, whether everything is in the box, and whether a carrier identity exists to address a collection to. The table below is the
whole rule set — every row the element fixes, in the order it evaluates them — and each row is one case of this document.

`ReadyForDeliveryDecisionTest` reads these cases through `prove cases --format json` and asserts one verdict per case. The
table is the specification; the test is the runner. Nothing here is an HTTP request: the decision is pure, so the cases are
the decision's own inputs and its own words (`ReadyForDeliveryDecision.Reason.wireName`).

Two rows a running order can never reach are cases here **because** the decision is pure — `positionsOpen` (packing is what
makes an order `packed`, so a `packed` order with an open position exists only in a test) and `pastHandover` (the order
reaches `delivered` only from the carrier's last leg). A data document covers what a running service cannot construct; that is
what makes it the right home for a decision table.

**example readiness:** one order, one question
```yaml
state: pending
positionsAllPacked: false
parcelRegistered: false
```

## the readiness question

**cases of readiness:** every row of DT-08, in the element's evaluation order
- #1 `state: pending` `positionsAllPacked: false` `parcelRegistered: false` nothing has happened yet, and there is no parcel
- #2 `state: assigned` `positionsAllPacked: false` `parcelRegistered: false` claimed, but a claim is not a parcel
- #3 `state: picking` `positionsAllPacked: false` `parcelRegistered: true` the first scan registered the parcel, the rest is on the shelf
- #4 `state: onHold` `positionsAllPacked: true` `parcelRegistered: true` a unit is in the wrong place, so the whole order is held
- #5 `state: packed` `positionsAllPacked: false` `parcelRegistered: true` a packed order with a position still open — unreachable from a running order
- #6 `state: packed` `positionsAllPacked: true` `parcelRegistered: true` packed, whole, and carrying a parcel
- #7 `state: readyForDelivery` `positionsAllPacked: true` `parcelRegistered: true` asked twice — the order already left
- #8 `state: delivered` `positionsAllPacked: true` `parcelRegistered: true` the courier took it, the order is closed
- #9 `state: packed` `positionsAllPacked: true` `parcelRegistered: false` packed and whole, but nothing to collect it
- #10 `state: delivered` `positionsAllPacked: true` `parcelRegistered: false` closed, and still no parcel to address

**expected:** the verdict the table answers, in its own words
| case of readiness | `verdict` |
|---|---|
| #1 | `noParcel` |
| #2 | `noParcel` |
| #3 | `notPacked` |
| #4 | `onHold` |
| #5 | `positionsOpen` |
| #6 | `grant` |
| #7 | `noOp` |
| #8 | `pastHandover` |
| #9 | `noParcel` |
| #10 | `noParcel` |
