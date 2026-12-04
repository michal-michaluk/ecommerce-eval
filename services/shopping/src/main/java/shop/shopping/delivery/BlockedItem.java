package shop.shopping.delivery;

import java.util.Objects;

public record BlockedItem(String offerNumber, EstimateReason reason) {

    public BlockedItem {
        Objects.requireNonNull(offerNumber, "offerNumber");
        Objects.requireNonNull(reason, "reason");
        if (reason != EstimateReason.OUT_OF_STOCK && reason != EstimateReason.UNAVAILABLE) {
            throw new IllegalArgumentException("a blocked line states a stock reason, got " + reason
                    + " — " + offerNumber + " carries no lane and no cut-off");
        }
    }

    static BlockedItem blocking(Shipment.Item item) {
        return new BlockedItem(item.offerNumber(), EstimateReason.of(item.availability()));
    }
}
