package shop.shopping.basket;

import java.util.Objects;

import shop.shopping.offer.Availability;
import shop.shopping.offer.OfferObservation;

final class OfferAvailabilityDecision {

    private OfferAvailabilityDecision() {
    }

    static Availability decide(OfferObservation observation) {
        Objects.requireNonNull(observation, "observation");
        return switch (observation.offerState()) {
            case notRead -> Availability.unreadable();
            case removed -> Availability.removed();
            case onSale -> onSale(observation.stock());
        };
    }

    private static Availability onSale(OfferObservation.Stock stock) {
        return switch (stock) {
            case OfferObservation.Stock.NotRead notRead -> Availability.availableWithoutStockRead();
            case OfferObservation.Stock.Quantity quantity -> quantity.someLeft()
                    ? Availability.available()
                    : Availability.outOfStock();
        };
    }
}
