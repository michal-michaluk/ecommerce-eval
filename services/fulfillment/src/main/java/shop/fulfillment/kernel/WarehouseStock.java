package shop.fulfillment.kernel;

import java.util.List;

public interface WarehouseStock {

    List<StockAtLocation> stockAt(ProductId productId);

    ReservationId reserve(ProductId productId, LocationCode location, int quantity);

    void release(ReservationId reservationId);

    IssueNote issue(ReservationId reservationId, List<PickedItem> picked);

    StockChangePage stockChanges(StockCursor cursor);
}
