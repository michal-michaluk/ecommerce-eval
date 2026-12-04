package shop.fulfillment.kernel;

import java.util.List;

public record Delivery(String methodCode, DeliveryLocation location) {

    public Delivery {
        if (methodCode == null || methodCode.isBlank()) {
            throw new FulfillmentException(FulfillmentException.Error.ORDER_INCOMPLETE, List.of("delivery.methodCode"));
        }
        if (location == null) {
            throw new FulfillmentException(FulfillmentException.Error.ORDER_INCOMPLETE, List.of("delivery.location"));
        }
    }
}
