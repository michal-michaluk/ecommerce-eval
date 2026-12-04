package shop.fulfillment.kernel;

public record CollectionHandle(String value) {

    public CollectionHandle {
        if (value == null || value.isBlank()) {
            throw new FulfillmentException(FulfillmentException.Error.COMMAND_VALUE_MISSING, "collectionHandle");
        }
    }
}
