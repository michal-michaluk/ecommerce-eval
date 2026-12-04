package shop.fulfillment.kernel;

import java.util.List;

public record Invoicing(String buyerName, String nip, Address address) {

    public Invoicing {
        if (buyerName == null || buyerName.isBlank()) {
            throw new FulfillmentException(FulfillmentException.Error.ORDER_INCOMPLETE, List.of("invoicing.buyerName"));
        }
        if (nip != null && nip.isBlank()) {
            throw new FulfillmentException(FulfillmentException.Error.ORDER_INCOMPLETE, List.of("invoicing.nip"));
        }
        if (address == null) {
            throw new FulfillmentException(FulfillmentException.Error.ORDER_INCOMPLETE, List.of("invoicing.address"));
        }
    }
}
