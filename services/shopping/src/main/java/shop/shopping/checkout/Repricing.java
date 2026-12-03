package shop.shopping.checkout;

import java.util.List;
import java.util.Objects;

import shop.shopping.money.Totals;

/**
 * What the customer would pay <strong>now</strong>, and how far that is from what the basket handed over (element 08 §Output,
 * D31, basket HAND-5) — the calculation's whole answer, storing nothing and emitting no event.
 *
 * <p>{@code lines} is the per-line answer, one entry per handover row in the handover's order, and it is the source of everything
 * element 11's {@code lines[]} renders: the snapshot pair or the handover pair, the line total and the state. {@code repricedTotals}
 * is this calculation's <em>own</em> four amounts — {@code productValue} the sum of the line totals, {@code discountValue} passed
 * through unchanged (D5), {@code delivery} the chosen method's price or the handover's rate (D16) and {@code totalWithDelivery}
 * their sum — and it is {@link Totals}, the one four-amount shape element 03 RULE-5 fixes for the handover and for this
 * calculation alike, so "the repriced totals, never the handover's" stays a fact of which value is passed where and never of a
 * second type.
 *
 * <p>{@code blocked} names the offer ids whose order line cannot be composed: every {@code unavailable} line and every line the read
 * left without a {@code productNumber} or a {@code name}, which in practice is the {@code stale} row of a failed read (RULE-3,
 * RULE-4). It is a separate output on purpose — a blocked checkout still answers every difference it can, which is what lets the
 * page show what is left (RULE-8, element 10 C5); an empty list is a checkout whose order can be composed.
 *
 * <p>{@code readAt} is deliberately absent: it is one instant per read (D52), the read's own answer, and element 03's
 * {@code repricedAt} is that instant — restating it here would be a second copy of an observation this calculation did not take.
 * Nothing here is rounded, so the three amounts are answered exactly as computed (RULE-7).
 *
 * @param lines          one re-priced line per handover row, in the handover's order
 * @param repricedTotals the four amounts the guard, the confirmation and the customer see (element 03 RULE-5)
 * @param difference     how far those amounts are from the handover's, in three signed parts (RULE-6)
 * @param blocked        the offer ids that block the order, empty when nothing does (Recommendation 2)
 */
record Repricing(
        List<RepricedLine> lines,
        Totals repricedTotals,
        Difference difference,
        List<String> blocked) {

    Repricing {
        lines = List.copyOf(Objects.requireNonNull(lines, "lines"));
        Objects.requireNonNull(repricedTotals, "repricedTotals");
        Objects.requireNonNull(difference, "difference");
        blocked = List.copyOf(Objects.requireNonNull(blocked, "blocked"));
    }
}
