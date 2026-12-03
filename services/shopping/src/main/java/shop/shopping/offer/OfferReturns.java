package shop.shopping.offer;

import java.util.List;

/**
 * What an offer's returns state — element 04's provider section {@code returns}, the KB's
 * {@code hasMerchantReturnPolicy} rendered beside the delivery sentence (element 03).
 *
 * <p>Three facts and no policy language: how many days a return is allowed, whether it is free, and which programmes the provider
 * enrols the offer in. Nothing here decides a refund — the returns a customer actually gets are the seller's terms, and this
 * object only carries the statement.
 *
 * @param days     the days a return is allowed, absent when the provider states none
 * @param free     whether the return is free; absent when the provider did not say, {@code false} when it said no
 * @param programs the return programmes the offer is enrolled in, in the provider's order, empty when none is stated
 */
public record OfferReturns(Integer days, Boolean free, List<String> programs) {

    public OfferReturns {
        if (days != null && days < 0) {
            throw new IllegalArgumentException("a return window cannot be negative, got " + days);
        }
        programs = programs == null ? List.of() : List.copyOf(programs);
    }
}
