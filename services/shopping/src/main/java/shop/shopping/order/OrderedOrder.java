package shop.shopping.order;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

import shop.shopping.money.Money;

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

    private static void ensureCharge(Money total, String orderHash) {
        Objects.requireNonNull(total, "total");
        if (total.kind() != Money.Kind.charge) {
            throw new IllegalArgumentException("the total of " + orderHash + " is stated as " + total.kind()
                    + ", a reported total is a charge and never a discount");
        }
    }
}
