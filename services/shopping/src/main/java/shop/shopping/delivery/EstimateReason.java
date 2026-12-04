package shop.shopping.delivery;

import shop.shopping.offer.ItemAvailability;

public enum EstimateReason {

    OUT_OF_STOCK,

    UNAVAILABLE,

    CUSTOM_ORDER,

    NO_LEG_DATA,

    NO_CUTOFF_CONFIGURED;

    static EstimateReason of(ItemAvailability availability) {
        return switch (availability) {
            case outOfStock -> OUT_OF_STOCK;
            case unavailable -> UNAVAILABLE;
            case available -> throw new IllegalArgumentException(
                    "an available line blocks no date, so it has no reason, got " + availability);
        };
    }
}
