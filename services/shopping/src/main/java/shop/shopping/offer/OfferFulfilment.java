package shop.shopping.offer;

public record OfferFulfilment(String warehouse, boolean customOrder) {

    public OfferFulfilment {
        if (warehouse != null && warehouse.isBlank()) {
            throw new IllegalArgumentException("a warehouse is named or absent, never blank");
        }
    }
}
