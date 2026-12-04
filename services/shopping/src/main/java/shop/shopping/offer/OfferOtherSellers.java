package shop.shopping.offer;

import shop.shopping.money.Money;

public record OfferOtherSellers(Integer offerCount, Money cheapestNew, Money cheapestOutlet, String fastestDelivery) {

    public OfferOtherSellers {
        if (offerCount != null && offerCount < 0) {
            throw new IllegalArgumentException("a seller count cannot be negative, got " + offerCount);
        }
        if (fastestDelivery != null && fastestDelivery.isBlank()) {
            throw new IllegalArgumentException("a delivery claim is stated or absent, never blank");
        }
        ensureOneCurrency(cheapestNew, cheapestOutlet);
    }

    private static void ensureOneCurrency(Money cheapestNew, Money cheapestOutlet) {
        if (cheapestNew != null && cheapestOutlet != null
                && !cheapestNew.currency().equals(cheapestOutlet.currency())) {
            throw new IllegalArgumentException("the outlet and new prices of one product are in one currency, got "
                    + cheapestOutlet.currency() + " and " + cheapestNew.currency());
        }
    }
}
