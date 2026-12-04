package shop.fulfillment.kernel;

public record ParcelState(
        ParcelId parcelId,
        ParcelReference reference,
        CarrierIdentity carrierIdentity,
        LegState legState) {

    public ParcelState {
        if (parcelId == null || reference == null || carrierIdentity == null || legState == null) {
            throw new FulfillmentException(FulfillmentException.Error.COMMAND_VALUE_MISSING, "parcelState");
        }
    }
}
