package shop.shopping.order;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

import shop.shopping.money.Money;

/**
 * Element 13 §{@code OrderedOrder}: the order {@code CustomerData#ordered} reports, so a CRM-side support question can be answered
 * from either system.
 *
 * <p>{@code orderHash} is the same identity fulfilment keys intake on, {@code placedAt} is the instant the guarded action passed,
 * and {@code processingId} is fulfilment's processing — the three facts that tie the CRM's view to the two systems that own the
 * order (element 12). {@code lines} carry the product number and the quantity only.
 *
 * <p><strong>{@code total} is the one money value that crosses to the CRM</strong> (Q18): the amount checkout charged, stated once
 * with the order and never read back into a calculation, so it is a report and not a second price authority. It is a charge,
 * because a history that summed a discount would disagree with the confirmation page the customer already saw.
 *
 * @param orderHash    the order's identity, minted once by the order composition (element 12)
 * @param placedAt     when the purchase became an obligation
 * @param processingId fulfilment's processing id
 * @param lines        what was bought, one entry per line of the order
 * @param total        the amount the customer paid, as checkout computed it — the only money here (Q18)
 */
public record OrderedOrder(String orderHash, Instant placedAt, String processingId, List<OrderedLine> lines, Money total) {

    public OrderedOrder {
        ensureStated(orderHash, "orderHash");
        ensureStated(processingId, "processingId");
        Objects.requireNonNull(placedAt, "placedAt");
        lines = List.copyOf(Objects.requireNonNull(lines, "lines"));
        ensureCharge(total, orderHash);
    }

    private static void ensureStated(String value, String component) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("the ordered order states no " + component);
        }
    }

    /**
     * The one money value is a charge: a reported total that subtracted a discount would disagree with the confirmation page the
     * customer already saw (Q18).
     */
    private static void ensureCharge(Money total, String orderHash) {
        Objects.requireNonNull(total, "total");
        if (total.kind() != Money.Kind.charge) {
            throw new IllegalArgumentException("the total of " + orderHash + " is stated as " + total.kind()
                    + ", a reported total is a charge and never a discount");
        }
    }
}
