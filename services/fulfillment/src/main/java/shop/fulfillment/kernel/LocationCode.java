package shop.fulfillment.kernel;

public record LocationCode(String value) implements Comparable<LocationCode> {

    public LocationCode {
        if (value == null || value.isBlank()) {
            throw new FulfillmentException(FulfillmentException.Error.LOCATION_CODE_MALFORMED, value);
        }
    }

    @Override
    public int compareTo(LocationCode other) {
        return value.compareTo(other.value);
    }
}
