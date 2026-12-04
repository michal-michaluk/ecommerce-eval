package shop.fulfillment.processing;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

import shop.fulfillment.kernel.FulfillmentException;
import shop.fulfillment.kernel.IssueNote;
import shop.fulfillment.kernel.WarehouseStock;

@Component
class WarehouseGoodsIssueIntegration {

    private final Optional<WarehouseStock> warehouse;
    private final ProcessingReservationRepository reservations;

    WarehouseGoodsIssueIntegration(Optional<WarehouseStock> warehouse,
                                   ProcessingReservationRepository reservations) {
        this.warehouse = warehouse;
        this.reservations = reservations;
    }

    void issueClaim(OrderProcessing processing) {
        reservations.findFor(processing.processingId()).stream()
                .filter(reservation -> !reservation.issued())
                .forEach(this::issue);
    }

    private void issue(ProcessingReservation reservation) {
        IssueNote note = answeringWarehouse().issue(reservation.reservationId(), List.of(reservation.pickedItem()));
        reservations.record(reservation.issuedAs(note));
    }

    private WarehouseStock answeringWarehouse() {
        return warehouse.orElseThrow(() -> new FulfillmentException(
                FulfillmentException.Error.WAREHOUSE_NOT_WIRED, "issuing the goods of a ready order"));
    }
}
