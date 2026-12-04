package shop.fulfillment.kernel;

import java.util.regex.Pattern;

public record ParcelId(String value) {

    private static final Pattern FORMAT = Pattern.compile("PCL-\\d{4}-\\d{4}");

    public ParcelId {
        if (value == null || !FORMAT.matcher(value).matches()) {
            throw new FulfillmentException(FulfillmentException.Error.PARCEL_ID_MALFORMED, value);
        }
    }
}
