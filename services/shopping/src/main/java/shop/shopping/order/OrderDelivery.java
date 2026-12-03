package shop.shopping.order;

import shop.shopping.error.ShoppingException;

/**
 * How the order travels: the chosen method's opaque code and its one destination (element 06 §Instance A, {@code Delivery.java}
 * on the receiving side).
 *
 * <p>{@code methodCode} is copied verbatim from the {@code DeliveryChoice} (RULE-8) — it is never enumerated, never re-mapped and
 * never defaulted, so renaming a method is a configuration change here and nowhere else. The price the catalogue charged for it
 * stays in the checkout: a delivery rate is money, and the order carries none (RULE-5).
 *
 * @param methodCode the catalogue's opaque code, non-blank
 * @param location   the one destination, consistent with its own kind (RULE-7)
 */
public record OrderDelivery(String methodCode, OrderLocation location) {

    public OrderDelivery {
        if (methodCode == null || methodCode.isBlank()) {
            throw new ShoppingException(ShoppingException.Error.ORDER_INCOMPLETE, "delivery.methodCode");
        }
        if (location == null) {
            throw new ShoppingException(ShoppingException.Error.ORDER_INCOMPLETE, "delivery.location");
        }
    }
}
