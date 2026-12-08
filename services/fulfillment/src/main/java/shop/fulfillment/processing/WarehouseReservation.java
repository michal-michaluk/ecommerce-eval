package shop.fulfillment.processing;

import lombok.Builder;

import java.time.LocalDate;
import java.util.List;

import shop.fulfillment.kernel.ReservationId;

@Builder
record WarehouseReservation(
        ReservationId reservationId,
        int orderPk,
        List<Integer> allocationPks,
        String issueDocument,
        LocalDate issueDate) {

    WarehouseReservation {
        allocationPks = List.copyOf(allocationPks);
    }

    boolean issued() {
        return issueDocument != null;
    }

    WarehouseReservation issuedAs(String issueDocument, LocalDate issueDate) {
        return new WarehouseReservation(reservationId, orderPk, allocationPks, issueDocument, issueDate);
    }
}
