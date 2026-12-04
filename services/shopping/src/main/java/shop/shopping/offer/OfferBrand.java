package shop.shopping.offer;

public record OfferBrand(String name, Boolean verified) {

    public OfferBrand {
        if (name != null && name.isBlank()) {
            throw new IllegalArgumentException("a brand name is stated or absent, never blank");
        }
    }
}
