package shop.shopping.offer;

public record OfferMedia(String url) {

    public OfferMedia {
        if (url == null || url.isBlank()) {
            throw new IllegalArgumentException("a picture is addressed by its url and none was stated");
        }
    }
}
