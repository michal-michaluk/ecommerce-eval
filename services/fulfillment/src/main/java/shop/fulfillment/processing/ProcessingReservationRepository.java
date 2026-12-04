package shop.fulfillment.processing;

import java.util.List;

import shop.fulfillment.kernel.OrderProcessingId;

interface ProcessingReservationRepository {

    void record(ProcessingReservation reservation);

    List<ProcessingReservation> findFor(OrderProcessingId processingId);
}
