package shop.fulfillment.kernel;

public record ParcelSequence(int index, int ofTotal) {

    public ParcelSequence {
        if (index < 1 || ofTotal < 1 || index > ofTotal) {
            throw new FulfillmentException(
                    FulfillmentException.Error.PARCEL_SEQUENCE_IMPOSSIBLE, index, ofTotal);
        }
    }
}
