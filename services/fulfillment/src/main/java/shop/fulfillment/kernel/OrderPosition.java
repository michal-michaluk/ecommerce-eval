package shop.fulfillment.kernel;

import java.util.List;

public record OrderPosition(String productNumber, String name, int quantity, PositionState state) {

    public OrderPosition {
        if (productNumber == null || productNumber.isBlank()) {
            throw new FulfillmentException(FulfillmentException.Error.PRODUCT_NUMBER_MALFORMED, productNumber);
        }
        if (quantity < 1) {
            throw new FulfillmentException(FulfillmentException.Error.QUANTITY_NOT_POSITIVE, quantity);
        }
        if (state == null) {
            throw new FulfillmentException(FulfillmentException.Error.ORDER_INCOMPLETE, List.of("positions.state"));
        }
    }

    public OrderPosition picked() {
        return new OrderPosition(productNumber, name, quantity, PositionState.PICKED);
    }

    public OrderPosition packed() {
        return new OrderPosition(productNumber, name, quantity, PositionState.PACKED);
    }
}
