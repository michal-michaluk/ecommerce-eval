package shop.fulfillment.kernel;

public record CarrierIdentity(String value) {

    public CarrierIdentity {
        if (value == null || value.isBlank()) {
            throw new FulfillmentException(FulfillmentException.Error.CARRIER_IDENTITY_MALFORMED, value);
        }
    }
}
