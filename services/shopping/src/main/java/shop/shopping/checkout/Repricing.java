package shop.shopping.checkout;

import java.util.List;
import java.util.Objects;

import shop.shopping.kernel.Money;

/**
 * What the customer would pay <strong>now</strong>, and how far that is from what the basket handed over (element 08 §Output,
 * D31, basket HAND-5) — the calculation's whole answer, storing nothing and emitting no event.
 *
 * <p>{@code lines} is the per-line answer, one entry per handover row in the handover's order, and it is the source of everything
 * element 11's {@code lines[]} renders: the snapshot pair or the handover pair, the line total and the state. {@code repricedTotals}
 * is this calculation's <em>own</em> four amounts — {@code productValue} the sum of the line totals, {@code discountValue} passed
 * through unchanged (D5), {@code delivery} the chosen method's price or the handover's rate (D16) and {@code totalWithDelivery}
 * their sum — and it is a type of its own rather than the handover's totals, so "the repriced totals, never the handover's"
 * (element 03 RULE-5) is kept by the compiler and not only by a name.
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

    /**
     * The four amounts of a re-pricing, in the names element 03 RULE-5 keeps: what the rows are worth, the basket's discount
     * reported beside them and never subtracted again (D5), the one delivery this checkout charges (D16) and the sum of the two.
     *
     * <p>It is not the handover's {@code Totals}: the components carry the same names because the spec names one shape, but this
     * type can only be built from a re-pricing, so no caller mixes the two. The kinds are not re-checked here — {@code discountValue}
     * is the handover's own amount passed through unchanged (D5), and a payload that stated it without a kind still reads as the
     * charge its own type defaults to.
     *
     * @param productValue      the sum of the line totals, exact in fine units (RULE-1)
     * @param discountValue     the handover's discount value, unchanged (D5)
     * @param delivery          the chosen method's price, or the handover's rate while none is chosen (RULE-5, D16)
     * @param totalWithDelivery {@code productValue + delivery}, the amount the payment confirmation is compared against (D22)
     */
    record Totals(
            Money productValue,
            Money discountValue,
            Money delivery,
            Money totalWithDelivery) {

        Totals {
            Objects.requireNonNull(productValue, "productValue");
            Objects.requireNonNull(discountValue, "discountValue");
            Objects.requireNonNull(delivery, "delivery");
            Objects.requireNonNull(totalWithDelivery, "totalWithDelivery");
        }
    }
}
