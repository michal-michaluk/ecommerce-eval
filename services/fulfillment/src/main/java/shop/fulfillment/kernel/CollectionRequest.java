package shop.fulfillment.kernel;

public record CollectionRequest(ParcelReference reference, CarrierIdentity carrierIdentity) {

    public CollectionRequest {
        if (reference == null || carrierIdentity == null) {
            throw new FulfillmentException(FulfillmentException.Error.COMMAND_VALUE_MISSING, "collectionRequest");
        }
    }
}
