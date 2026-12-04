package shop.fulfillment.kernel;

import java.util.List;

public record Payment(String methodCode) {

    public Payment {
        if (methodCode == null || methodCode.isBlank()) {
            throw new FulfillmentException(FulfillmentException.Error.ORDER_INCOMPLETE, List.of("payment.methodCode"));
        }
    }
}
