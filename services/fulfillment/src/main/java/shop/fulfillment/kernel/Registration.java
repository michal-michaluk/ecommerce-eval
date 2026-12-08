package shop.fulfillment.kernel;

public record Registration(ParcelReference reference, CarrierIdentity carrierIdentity, ParcelSequence sequence) {

    public Registration {
        if (reference == null || carrierIdentity == null || sequence == null) {
            throw new FulfillmentException(FulfillmentException.Error.COMMAND_VALUE_MISSING, "registration");
        }
    }
}
