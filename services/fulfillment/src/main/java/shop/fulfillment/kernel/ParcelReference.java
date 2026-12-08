package shop.fulfillment.kernel;

public record ParcelReference(String value) {

    private static final int MAX_LENGTH = 50;

    public ParcelReference {
        if (value == null || value.isBlank() || value.length() > MAX_LENGTH) {
            throw new FulfillmentException(FulfillmentException.Error.PARCEL_REFERENCE_MALFORMED, value);
        }
    }
}
