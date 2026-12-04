package shop.fulfillment.kernel;

import java.util.List;

public record StockChangePage(StockCursor nextCursor, List<StockChange> changes) {

    public StockChangePage {
        if (nextCursor == null || changes == null) {
            throw new FulfillmentException(FulfillmentException.Error.COMMAND_VALUE_MISSING, "stockChangePage");
        }
        changes = List.copyOf(changes);
    }
}
