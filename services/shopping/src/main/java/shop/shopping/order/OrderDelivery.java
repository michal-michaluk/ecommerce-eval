package shop.shopping.order;

import shop.shopping.error.ShoppingException;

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
