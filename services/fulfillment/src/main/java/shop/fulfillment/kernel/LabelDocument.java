package shop.fulfillment.kernel;

public record LabelDocument(byte[] bytes, String format) {

    public LabelDocument {
        if (bytes == null || bytes.length == 0) {
            throw new FulfillmentException(FulfillmentException.Error.COMMAND_VALUE_MISSING, "labelBytes");
        }
        if (format == null || format.isBlank()) {
            throw new FulfillmentException(FulfillmentException.Error.COMMAND_VALUE_MISSING, "labelFormat");
        }
        bytes = bytes.clone();
    }

    @Override
    public byte[] bytes() {
        return bytes.clone();
    }
}
