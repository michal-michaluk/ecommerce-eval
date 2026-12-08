package shop.fulfillment.parcel;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

import shop.fulfillment.kernel.CarrierPort;

@Component
class CarrierPollingIntegration {

    static final String DEFAULT_POLL_INTERVAL = "60s";

    private final Optional<CarrierPort> carrier;
    private final ParcelRepository parcels;

    CarrierPollingIntegration(Optional<CarrierPort> carrier, ParcelRepository parcels) {
        this.carrier = carrier;
        this.parcels = parcels;
    }

    @Scheduled(fixedDelayString = "${fulfillment.carrier.poll-interval:" + DEFAULT_POLL_INTERVAL + "}",
            initialDelayString = "${fulfillment.carrier.poll-interval:" + DEFAULT_POLL_INTERVAL + "}")
    @Transactional
    void poll() {
        carrier.ifPresent(this::read);
    }

    private void read(CarrierPort port) {
        parcels.awaitingDelivery().forEach(parcel -> read(port, parcel));
    }

    private void read(CarrierPort port, ParcelEditor parcel) {
        port.status(parcel.toParcelState().carrierIdentity()).forEach(parcel::applyNotification);
        if (!parcel.events.isEmpty()) {
            parcels.save(parcel);
        }
    }
}
