package shop.shopping.basket;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.fasterxml.jackson.annotation.JsonProperty;

import shop.shopping.delivery.BlockedItem;
import shop.shopping.delivery.EstimateReason;
import shop.shopping.handover.ShipmentEstimate;
import shop.shopping.money.Money;
import shop.shopping.money.Totals;
import shop.shopping.offer.Availability;

record BasketContent(
        String basketId,
        BasketState state,
        String currency,
        List<Item> items,
        List<Shipment> shipments,
        Totals totals,
        List<DeliveryEstimateView> deliveryEstimates) {

    BasketContent {
        Objects.requireNonNull(basketId, "basketId");
        Objects.requireNonNull(state, "state");
        Objects.requireNonNull(currency, "currency");
        Objects.requireNonNull(items, "items");
        Objects.requireNonNull(shipments, "shipments");
        Objects.requireNonNull(totals, "totals");
        Objects.requireNonNull(deliveryEstimates, "deliveryEstimates");
        items = List.copyOf(items);
        shipments = List.copyOf(shipments);
        deliveryEstimates = List.copyOf(deliveryEstimates);
    }

    static BasketContent of(Basket basket, Totals totals, List<ShipmentEstimate> estimates, Money shipmentDelivery) {
        Objects.requireNonNull(basket, "basket");
        Objects.requireNonNull(totals, "totals");
        Objects.requireNonNull(estimates, "estimates");
        Objects.requireNonNull(shipmentDelivery, "shipmentDelivery");
        return new BasketContent(basket.basketId().value(), basket.state(), basket.currency(),
                basket.items().stream().map(BasketContent::itemOf).toList(),
                shipmentsOf(basket.items(), shipmentDelivery), totals,
                estimates.stream().map(DeliveryEstimateView::of).toList());
    }

    private static Item itemOf(BasketItem item) {
        Money currentPrice = item.lastKnown().currentPrice();
        return new Item(item.offerId(), item.seller(), item.lastKnown().title(), item.lastKnown().picture(),
                item.quantity(), item.selected(), AvailabilityView.of(item.availability()), currentPrice,
                item.lastKnown().discount(), currentPrice.times(item.quantity()));
    }

    private static List<Shipment> shipmentsOf(List<BasketItem> items, Money shipmentDelivery) {
        return ShipmentEstimates.shipmentsOf(items).entrySet().stream()
                .map(shipment -> shipmentOf(shipment, shipmentDelivery))
                .toList();
    }

    private static Shipment shipmentOf(Map.Entry<String, List<BasketItem>> shipment, Money delivery) {
        List<BasketItem> rows = shipment.getValue();
        return new Shipment(shipment.getKey(), rows.stream().map(BasketItem::offerId).toList(),
                rows.stream()
                        .map(row -> row.lastKnown().currentPrice().times(row.quantity()))
                        .reduce(Money.zero(delivery.currency()), Money::plus),
                delivery);
    }

    record Item(
            String offerId,
            String seller,
            String title,
            String picture,
            int quantity,
            boolean selected,
            AvailabilityView availability,
            Money currentPrice,
            Money discount,
            Money lineTotal) {
    }

    record Shipment(String seller, List<String> items, Money productValue, Money delivery) {
    }

    record AvailabilityView(Availability.Status status, boolean stale) {

        static AvailabilityView of(Availability availability) {
            return new AvailabilityView(availability.status(), availability.stale());
        }
    }

    record DeliveryEstimateView(
            String seller,
            @JsonProperty("eta_date") LocalDate etaDate,
            @JsonProperty("dispatch_day") LocalDate dispatchDay,
            @JsonProperty("transit_days") Integer transitDays,
            String calendar,
            EstimateReason reason,
            @JsonProperty("blocked_items") List<BlockedLine> blockedItems) {

        DeliveryEstimateView {
            Objects.requireNonNull(seller, "seller");
            Objects.requireNonNull(blockedItems, "blockedItems");
            blockedItems = List.copyOf(blockedItems);
        }

        static DeliveryEstimateView of(ShipmentEstimate estimate) {
            return new DeliveryEstimateView(estimate.seller(), estimate.etaDate(), estimate.dispatchDay(),
                    estimate.transitDays(), estimate.calendar(), estimate.reason(),
                    estimate.blockedItems().stream().map(BlockedLine::of).toList());
        }

        record BlockedLine(@JsonProperty("offer_number") String offerNumber, EstimateReason reason) {

            BlockedLine {
                Objects.requireNonNull(offerNumber, "offerNumber");
                Objects.requireNonNull(reason, "reason");
            }

            static BlockedLine of(BlockedItem item) {
                return new BlockedLine(item.offerNumber(), item.reason());
            }
        }
    }
}
