package shop.fulfillment.kernel;

import lombok.Builder;

import java.time.Instant;

@Builder
public record StockChange(
        ProductId productNumber,
        LocationCode location,
        int available,
        int reserved,
        Instant observedAt) {

    public StockChange {
        if (productNumber == null || location == null || observedAt == null) {
            throw new FulfillmentException(FulfillmentException.Error.COMMAND_VALUE_MISSING, "stockChange");
        }
        if (available < 0 || reserved < 0) {
            throw new FulfillmentException(
                    FulfillmentException.Error.QUANTITY_NOT_POSITIVE, Math.min(available, reserved));
        }
    }
}
