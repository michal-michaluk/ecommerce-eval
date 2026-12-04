package shop.fulfillment.kernel;

import java.util.List;

public record OrderLine(String productNumber, String name, int quantity) {

    public OrderLine {
        if (productNumber == null || productNumber.isBlank()) {
            throw new FulfillmentException(FulfillmentException.Error.ORDER_INCOMPLETE,
                    List.of("lines.productNumber"));
        }
        if (name == null || name.isBlank()) {
            throw new FulfillmentException(FulfillmentException.Error.ORDER_INCOMPLETE, List.of("lines.name"));
        }
        if (quantity < 1) {
            throw new FulfillmentException(FulfillmentException.Error.ORDER_INCOMPLETE, List.of("lines.quantity"));
        }
    }
}
