package shop.fulfillment.kernel;

import java.util.regex.Pattern;

public record OrderProcessingId(String value) {

    private static final Pattern FORMAT = Pattern.compile("OP-\\d{4}-\\d{4}");

    public OrderProcessingId {
        if (value == null || !FORMAT.matcher(value).matches()) {
            throw new FulfillmentException(FulfillmentException.Error.PROCESSING_ID_MALFORMED, value);
        }
    }
}
