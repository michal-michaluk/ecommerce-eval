package shop.fulfillment.kernel;

public record LabelRequest(
        ParcelReference reference,
        CarrierIdentity carrierIdentity,
        String format,
        String layout) {

    public LabelRequest {
        if (reference == null || carrierIdentity == null) {
            throw new FulfillmentException(FulfillmentException.Error.COMMAND_VALUE_MISSING, "labelRequest");
        }
        if (format == null || format.isBlank() || layout == null || layout.isBlank()) {
            throw new FulfillmentException(FulfillmentException.Error.COMMAND_VALUE_MISSING, "labelFormat");
        }
    }
}
