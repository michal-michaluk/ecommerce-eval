package shop.shopping.basket;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

import shop.shopping.delivery.BlockedItem;
import shop.shopping.delivery.DeliveryEstimate;
import shop.shopping.delivery.DeliveryTimeConfiguration;
import shop.shopping.delivery.DeliveryTimeConfigurationRead;
import shop.shopping.delivery.EstimateAnswer;
import shop.shopping.delivery.EstimateReason;
import shop.shopping.delivery.Shipment;
import shop.shopping.handover.ShipmentEstimate;
import shop.shopping.offer.Availability;
import shop.shopping.offer.ItemAvailability;
import shop.shopping.offer.OfferFulfilment;

record ShipmentEstimates(DeliveryTimeConfigurationRead configurations, OfferCatalog offers, ConfirmAt confirmAt) {

    private static final String COUNTRY = "PL";

    ShipmentEstimates {
        Objects.requireNonNull(configurations, "configurations");
        Objects.requireNonNull(offers, "offers");
        Objects.requireNonNull(confirmAt, "confirmAt");
    }

    List<ShipmentEstimate> of(List<BasketItem> items, String statedConfirmAt) {
        Map<String, List<BasketItem>> shipments = shipmentsOf(items);
        if (shipments.isEmpty()) {
            return List.of();
        }
        Optional<DeliveryTimeConfiguration> configuration = configurations.read(COUNTRY);
        return shipments.entrySet().stream()
                .map(shipment -> ShipmentEstimate.of(shipment.getKey(),
                        answerOf(shipment.getValue(), configuration, statedConfirmAt)))
                .toList();
    }

    static Map<String, List<BasketItem>> shipmentsOf(List<BasketItem> items) {
        Objects.requireNonNull(items, "items");
        return items.stream()
                .filter(BasketItem::counted)
                .collect(Collectors.groupingBy(BasketItem::seller, LinkedHashMap::new, Collectors.toList()));
    }

    private EstimateAnswer answerOf(List<BasketItem> rows, Optional<DeliveryTimeConfiguration> read,
            String statedConfirmAt) {
        if (read.isEmpty()) {
            return refusedAlongTheWay(rows, null);
        }
        DeliveryTimeConfiguration configuration = read.get();
        return shipmentOf(rows, configuration, statedConfirmAt)
                .map(shipment -> new DeliveryEstimate(configuration).calculate(shipment))
                .orElseGet(() -> refusedAlongTheWay(rows, configuration));
    }

    private Optional<Shipment> shipmentOf(List<BasketItem> rows, DeliveryTimeConfiguration configuration,
            String statedConfirmAt) {
        Optional<OfferFulfilment> fulfilment = offers.fulfilmentOf(rows.getFirst().offerId())
                .filter(legs -> legs.warehouse() != null);
        LocalDateTime confirmOn = confirmAt.at(configuration.timeZone(), statedConfirmAt);
        return fulfilment.map(legs -> new Shipment(rows.getFirst().seller(), confirmOn, legs.warehouse(),
                configuration.defaultLane().carrier(), configuration.defaultLane().service(),
                configuration.defaultDeliveryZone(), legs.customOrder(), itemsOf(rows)));
    }

    private static EstimateAnswer refusedAlongTheWay(List<BasketItem> rows, DeliveryTimeConfiguration configuration) {
        List<BlockedItem> blocked = blockedOf(rows);
        int version = configuration == null ? 0 : configuration.version();
        return EstimateAnswer.refused(blocked.isEmpty() ? EstimateReason.NO_LEG_DATA : blocked.getFirst().reason(), blocked,
                version);
    }

    private static List<Shipment.Item> itemsOf(List<BasketItem> rows) {
        return rows.stream()
                .map(row -> new Shipment.Item(row.offerId(), availabilityOf(row.availability().status())))
                .toList();
    }

    private static List<BlockedItem> blockedOf(List<BasketItem> rows) {
        return rows.stream()
                .filter(row -> row.availability().blocksHandover())
                .map(row -> new BlockedItem(row.offerId(), blockedReasonOf(row.availability().status())))
                .toList();
    }

    private static ItemAvailability availabilityOf(Availability.Status status) {
        return switch (status) {
            case available -> ItemAvailability.available;
            case outOfStock -> ItemAvailability.outOfStock;
            case unavailable -> ItemAvailability.unavailable;
        };
    }

    private static EstimateReason blockedReasonOf(Availability.Status status) {
        return switch (status) {
            case outOfStock -> EstimateReason.OUT_OF_STOCK;
            case unavailable -> EstimateReason.UNAVAILABLE;
            case available -> throw new IllegalArgumentException("an available row blocks no shipment, got " + status);
        };
    }
}
