package shop.shopping.offer;

/**
 * One picture of an offer — the entry type of element 04's provider section {@code media[]}.
 *
 * <p>The provider states the pictures in display order and the page renders them in that order, so the first entry of
 * {@link OfferContent#media()} is the main image and the rest is the gallery (element 03 "Gallery"). No size, ratio or crop is
 * carried: those are the view's and the feed's business, not the offer's.
 *
 * @param url the picture's address as the provider states it — never blank
 */
public record OfferMedia(String url) {

    public OfferMedia {
        if (url == null || url.isBlank()) {
            throw new IllegalArgumentException("a picture is addressed by its url and none was stated");
        }
    }
}
