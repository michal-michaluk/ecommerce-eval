package shop.fulfillment.processing;

import lombok.Builder;

import java.time.LocalDate;

import shop.fulfillment.kernel.IssueNote;
import shop.fulfillment.kernel.LocationCode;
import shop.fulfillment.kernel.OrderProcessingId;
import shop.fulfillment.kernel.PickedItem;
import shop.fulfillment.kernel.ProductId;
import shop.fulfillment.kernel.ReservationId;

@Builder
record ProcessingReservation(
        OrderProcessingId processingId,
        ProductId productNumber,
        LocationCode location,
        int quantity,
        ReservationId reservationId,
        String issueDocument,
        LocalDate issueDate) {

    static ProcessingReservation takenFor(OrderProcessingId processingId, ProductId productNumber,
                                          LocationCode location, int quantity, ReservationId reservationId) {
        return new ProcessingReservation(processingId, productNumber, location, quantity, reservationId, null, null);
    }

    boolean issued() {
        return issueDocument != null;
    }

    PickedItem pickedItem() {
        return new PickedItem(productNumber, location, quantity);
    }

    ProcessingReservation issuedAs(IssueNote note) {
        return new ProcessingReservation(processingId, productNumber, location, quantity, reservationId,
                note.documentNumber(), note.date());
    }
}
