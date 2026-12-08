package shop.shopping.order;

import java.time.Instant;
import java.util.Objects;

public record ArchivedBasket(String basketId, String checkoutId, Instant orderedAt) {

    public ArchivedBasket {
        Objects.requireNonNull(basketId, "basketId");
        Objects.requireNonNull(checkoutId, "checkoutId");
        Objects.requireNonNull(orderedAt, "orderedAt");
    }
}
