package shop.shopping.order;

import shop.shopping.error.ShoppingException;

public record OrderLine(String productNumber, String name, int quantity) {

    public OrderLine {
        if (productNumber == null || productNumber.isBlank()) {
            throw new ShoppingException(ShoppingException.Error.ORDER_INCOMPLETE, "lines.productNumber");
        }
        if (name == null || name.isBlank()) {
            throw new ShoppingException(ShoppingException.Error.ORDER_INCOMPLETE, "lines.name");
        }
        if (quantity < 1) {
            throw new ShoppingException(ShoppingException.Error.ORDER_INCOMPLETE, "lines.quantity");
        }
    }
}
