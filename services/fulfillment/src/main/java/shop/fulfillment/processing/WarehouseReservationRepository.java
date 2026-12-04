package shop.fulfillment.processing;

import java.util.Optional;

import shop.fulfillment.kernel.ReservationId;

interface WarehouseReservationRepository {

    Optional<WarehouseReservation> find(ReservationId reservationId);

    void record(WarehouseReservation reservation);

    void forget(ReservationId reservationId);
}
