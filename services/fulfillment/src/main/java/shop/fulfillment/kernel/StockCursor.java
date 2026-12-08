package shop.fulfillment.kernel;

public record StockCursor(String value) {

    public StockCursor {
        if (value == null) {
            throw new FulfillmentException(FulfillmentException.Error.COMMAND_VALUE_MISSING, "stockCursor");
        }
    }
}
