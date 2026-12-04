package shop.shopping.handover;

import java.util.Objects;

public record CheckoutHandover(String handoverId, long revision, String checkoutId) {

    public CheckoutHandover {
        Objects.requireNonNull(handoverId, "handoverId");
        Objects.requireNonNull(checkoutId, "checkoutId");
    }
}
