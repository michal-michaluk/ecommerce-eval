package shop.fulfillment.processing;

import java.util.ArrayList;
import java.util.List;

import shop.fulfillment.kernel.FulfillmentException;
import shop.fulfillment.kernel.LocationCode;
import shop.fulfillment.kernel.OrderPosition;
import shop.fulfillment.kernel.OrderProcessingId;
import shop.fulfillment.kernel.ProductId;
import shop.fulfillment.kernel.ReservationId;
import shop.fulfillment.kernel.StockAtLocation;
import shop.fulfillment.kernel.WarehouseStock;

class WarehouseReservations {

    private final WarehouseStock warehouse;
    private final List<ProcessingReservation> taken = new ArrayList<>();

    private WarehouseReservations(WarehouseStock warehouse) {
        this.warehouse = warehouse;
    }

    static WarehouseReservations on(WarehouseStock warehouse) {
        return new WarehouseReservations(warehouse);
    }

    List<ProcessingReservation> reserveEvery(OrderProcessingId processingId, List<OrderPosition> positions) {
        try {
            positions.forEach(position -> reserve(processingId, position));
        } catch (RuntimeException failure) {
            releaseAll();
            throw failure;
        }
        return List.copyOf(taken);
    }

    void releaseAll() {
        taken.forEach(reservation -> warehouse.release(reservation.reservationId()));
    }

    private void reserve(OrderProcessingId processingId, OrderPosition position) {
        ProductId product = new ProductId(position.productNumber());
        LocationCode location = stockedLocation(product, position.quantity());
        ReservationId reservationId = warehouse.reserve(product, location, position.quantity());
        taken.add(ProcessingReservation.takenFor(processingId, product, location, position.quantity(), reservationId));
    }

    private LocationCode stockedLocation(ProductId product, int quantity) {
        return warehouse.stockAt(product).stream()
                .filter(place -> place.available() >= quantity)
                .map(StockAtLocation::code)
                .findFirst()
                .orElseThrow(() -> new FulfillmentException(
                        FulfillmentException.Error.STOCK_OBSERVATION_MISSING, product.value()));
    }
}
