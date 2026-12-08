package shop.fulfillment.processing;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import shop.fulfillment.kernel.OrderProcessingId;

class FakeProcessingReservations implements ProcessingReservationRepository {

    final Map<String, ProcessingReservation> rows = new LinkedHashMap<>();

    @Override
    public void record(ProcessingReservation reservation) {
        rows.put(reservation.reservationId().value(), reservation);
    }

    @Override
    public List<ProcessingReservation> findFor(OrderProcessingId processingId) {
        return rows.values().stream()
                .filter(row -> row.processingId().equals(processingId))
                .toList();
    }

    List<ProcessingReservation> recorded() {
        return new ArrayList<>(rows.values());
    }
}
