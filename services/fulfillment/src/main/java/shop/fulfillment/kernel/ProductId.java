package shop.fulfillment.kernel;

public record ProductId(String value) {

    public ProductId {
        if (value == null || value.isBlank()) {
            throw new FulfillmentException(FulfillmentException.Error.PRODUCT_NUMBER_MALFORMED, value);
        }
    }
}
