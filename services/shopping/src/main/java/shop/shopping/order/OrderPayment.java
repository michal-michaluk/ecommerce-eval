package shop.shopping.order;

import shop.shopping.error.ShoppingException;

public record OrderPayment(String methodCode) {

    public OrderPayment {
        if (methodCode == null || methodCode.isBlank()) {
            throw new ShoppingException(ShoppingException.Error.ORDER_INCOMPLETE, "payment.methodCode");
        }
    }
}
