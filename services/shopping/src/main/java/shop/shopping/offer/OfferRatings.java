package shop.shopping.offer;

import java.math.BigDecimal;

public record OfferRatings(BigDecimal average, Integer scale, Integer ratings, Integer reviews) {

    public OfferRatings {
        ensureNotNegative(scale, "a rating scale");
        ensureNotNegative(ratings, "a rating count");
        ensureNotNegative(reviews, "a review count");
    }

    private static void ensureNotNegative(Integer value, String what) {
        if (value != null && value < 0) {
            throw new IllegalArgumentException(what + " cannot be negative, got " + value);
        }
    }
}
