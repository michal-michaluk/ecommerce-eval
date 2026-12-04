package shop.fulfillment.kernel;

import java.util.Optional;

public interface Parcels {

    Optional<ParcelState> registeredFor(OrderProcessingId processingId);

    ParcelId register(OrderProcessingId processingId, Delivery delivery);

    void requestCollection(ParcelId parcelId);
}
