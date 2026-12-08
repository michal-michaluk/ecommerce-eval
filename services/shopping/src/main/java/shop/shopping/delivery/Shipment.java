package shop.shopping.delivery;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

import shop.shopping.offer.ItemAvailability;

public record Shipment(
        String shipmentId,
        LocalDateTime confirmAt,
        String warehouse,
        String carrier,
        String service,
        String deliveryZone,
        boolean customOrder,
        List<Item> items) {

    public record Item(String offerNumber, ItemAvailability availability) {

        public Item {
            Objects.requireNonNull(offerNumber, "offerNumber");
            Objects.requireNonNull(availability, "availability");
        }
    }

    public Shipment {
        Objects.requireNonNull(shipmentId, "shipmentId");
        Objects.requireNonNull(confirmAt, "confirmAt");
        Objects.requireNonNull(warehouse, "warehouse");
        Objects.requireNonNull(carrier, "carrier");
        Objects.requireNonNull(service, "service");
        Objects.requireNonNull(deliveryZone, "deliveryZone");
        items = List.copyOf(Objects.requireNonNull(items, "items"));
    }
}
