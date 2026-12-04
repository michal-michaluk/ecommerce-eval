package shop.fulfillment.processing;

import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.Optional;

import shop.fulfillment.kernel.FulfillmentException;
import shop.fulfillment.kernel.WarehouseStock;

@Component
class WarehouseReservationsIntegration {

    private final Optional<WarehouseStock> warehouse;
    private final ProcessingReservationRepository reservations;

    WarehouseReservationsIntegration(Optional<WarehouseStock> warehouse,
                                     ProcessingReservationRepository reservations) {
        this.warehouse = warehouse;
        this.reservations = reservations;
    }

    void reserveClaim(OrderProcessing claimed) {
        WarehouseReservations taken = WarehouseReservations.on(answeringWarehouse());
        releaseWhenTheTransactionFails(taken);
        taken.reserveEvery(claimed.processingId(), claimed.positions()).forEach(reservations::record);
    }

    private WarehouseStock answeringWarehouse() {
        return warehouse.orElseThrow(() -> new FulfillmentException(
                FulfillmentException.Error.WAREHOUSE_NOT_WIRED, "reserving a claim"));
    }

    private static void releaseWhenTheTransactionFails(WarehouseReservations reservations) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new ReleaseOnFailure(reservations));
        }
    }

    static final class ReleaseOnFailure implements TransactionSynchronization {

        private final WarehouseReservations reservations;

        ReleaseOnFailure(WarehouseReservations reservations) {
            this.reservations = reservations;
        }

        @Override
        public void afterCompletion(int status) {
            if (status != STATUS_COMMITTED) {
                reservations.releaseAll();
            }
        }
    }
}
