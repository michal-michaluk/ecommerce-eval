package shop.shopping.offer;

import java.math.BigDecimal;

/**
 * What an offer's ratings state — element 04's provider section {@code ratings}, the capture's
 * {@code 4,87 (79 ocen | 21 recenzji)} (element 03 "Rating counters").
 *
 * <p>Four stated facts and no derived one: the average the provider publishes and the scale it is published on, how many rated
 * and how many wrote a review. Neither count is derived from the other, and the average is carried, never recomputed from a
 * distribution this service does not hold.
 *
 * <p><strong>Three keys are not modelled, for one reason:</strong> the transcription vocabulary names them
 * ({@code materials/transcription-template.json}: {@code ratings.distribution}, {@code ratings.mostHelpfulReview} and its
 * {@code stars}/{@code date}/{@code author}/{@code body}/{@code pros}/{@code cons}) and element 03's {@code ViewRatings} capability
 * names the first two, but no provider golden states a single value of either, so their shape — a per-star histogram as a map or
 * as an array, a review with prose and two lists — would be invented here. {@code scale} is modelled because its shape has no such
 * ambiguity: it is the one number the published average is read against.
 *
 * @param average the published average, absent when the provider states none
 * @param scale   the maximum the average is published on ({@code 5} in the capture), absent when the provider states none
 * @param ratings how many ratings the offer received, absent when the provider states none
 * @param reviews how many written reviews the offer received, absent when the provider states none
 */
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
