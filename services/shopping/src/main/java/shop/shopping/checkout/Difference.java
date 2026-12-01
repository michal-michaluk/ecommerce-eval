package shop.shopping.checkout;

import java.util.Objects;

import shop.shopping.kernel.Money;
import shop.shopping.kernel.ShoppingException;

/**
 * How far the re-priced totals are from the handover's, in the three parts element 03 RULE-5 names (element 08 §Output, D31): the
 * product value, the delivery and the total. No fourth part exists — a line's movement is read off its
 * {@link RepricedLine#handoverPrice()} against its {@link RepricedLine#currentPrice()}, and a per-line difference is exactly the
 * fourth number RULE-8 refuses.
 *
 * <p>Each part is a {@link Movement}: a {@link DifferenceDirection} and a <strong>non-negative</strong> {@code Money}, because
 * {@link Money} may not hold a negative amount (RULE-6). Every part is computed against the handover's own totals and never against
 * a re-sum of its lines (Recommendation 1), so a handover whose totals disagree with its lines shows up as a divergence of the
 * identity {@code totalWithDelivery = productValue + delivery} rather than being hidden by re-summing.
 *
 * <p>A {@code stale} or {@code unavailable} line contributes {@code 0} to all three parts, so for a handover whose totals agree
 * with its lines that identity holds in signed fine units, and the returned amounts are never rounded: the single rounding step
 * belongs to the {@code pl-PL} render, where the delivery is drawn last as {@code round(total) − round(productValue)} (RULE-7).
 *
 * @param productValue      {@code productValue − handover.totals.productValue}
 * @param delivery          {@code delivery − handover.totals.delivery}, the whole of D16's replacement
 * @param totalWithDelivery {@code totalWithDelivery − handover.totals.totalWithDelivery}
 */
record Difference(Movement productValue, Movement delivery, Movement totalWithDelivery) {

    Difference {
        Objects.requireNonNull(productValue, "productValue");
        Objects.requireNonNull(delivery, "delivery");
        Objects.requireNonNull(totalWithDelivery, "totalWithDelivery");
    }

    /**
     * One part of the difference: which way it moved and by how much, the amount always non-negative (RULE-6).
     *
     * <p>The two components are one answer, so a direction that contradicts its amount is refused: {@link
     * DifferenceDirection#same} states {@code 0} and nothing else does, while {@code cheaper} and {@code dearer} state a positive
     * amount — a "dearer by nothing" would be the accidental zero RULE-7 forbids a direction from appearing beside.
     *
     * @param direction the way {@code now} sits against {@code before}
     * @param amount    the distance between the two, never negative — zero exactly when {@code direction} is {@code same}
     */
    record Movement(DifferenceDirection direction, Money amount) {

        Movement {
            Objects.requireNonNull(direction, "direction");
            Objects.requireNonNull(amount, "amount");
            ensureDirectionAndAmountAgree(direction, amount);
        }

        private static void ensureDirectionAndAmountAgree(DifferenceDirection direction, Money amount) {
            if (direction == DifferenceDirection.same && amount.amount() != 0) {
                throw new IllegalArgumentException("a same movement states no amount, got " + amount.amount());
            }
            if (direction != DifferenceDirection.same && amount.amount() == 0) {
                throw new IllegalArgumentException("a " + direction + " movement states a positive amount");
            }
        }

        /**
         * The movement from {@code before} to {@code now}: the sign becomes the direction and the amount stays positive, so no
         * negative {@code Money} is ever constructed (RULE-6). Both amounts are in the handover's one currency — nothing is
         * converted, and a foreign one is refused rather than compared numerically — and the comparison is in fine units, never on
         * rounded values (RULE-7).
         *
         * @param now    the re-priced amount, the figure of record
         * @param before the handover's amount, what the customer was shown
         * @return the part stating which way, and by how much, the amount moved
         */
        static Movement between(Money now, Money before) {
            ensureSameCurrency(now, before);
            int order = Long.compare(now.amount(), before.amount());
            if (order == 0) {
                return new Movement(DifferenceDirection.same, Money.zero(before.currency()));
            }
            return order < 0
                    ? new Movement(DifferenceDirection.cheaper, before.minus(now))
                    : new Movement(DifferenceDirection.dearer, now.minus(before));
        }

        private static void ensureSameCurrency(Money now, Money before) {
            if (!now.currency().equals(before.currency())) {
                throw new ShoppingException(ShoppingException.Error.CURRENCY_MISMATCH,
                        now.currency(), before.currency());
            }
        }
    }
}
