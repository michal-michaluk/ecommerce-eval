package shop.shopping.offer;

import shop.shopping.money.Money;

/**
 * The other sellers of the same product — element 04's provider section {@code other_sellers}, rendered as the capture's
 * {@code Ten produkt od innych sprzedających (71)} and shaped as the KB's {@code AggregateOffer}
 * ({@code product-detail-presentation.md:74-77}).
 *
 * <p>It answers the one question the block asks — how many others sell it, at what cheapest price new, at what cheapest price from
 * an outlet, and how fast — and nothing about the offer this page is on: these are other people's prices, carried as stated and
 * never compared with ours.
 *
 * <p>{@code fastestDelivery} is another seller's own wording for their speed. It is a carrier-side claim about a different offer
 * and it is never merged with the promise this service makes (L3 is not L2, {@code promise-vs-reality.md:7-15}).
 *
 * @param offerCount       how many other sellers the provider counts, absent when it states none
 * @param cheapestNew      the cheapest price for a new item, absent when none is stated
 * @param cheapestOutlet   the cheapest price for an outlet item, absent when none is stated
 * @param fastestDelivery  the fastest delivery the provider states for another seller, absent when none is stated
 */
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

    /** Two prices of one block are compared with each other, so they are in one currency or neither is stated (Money RULE-2). */
    private static void ensureOneCurrency(Money cheapestNew, Money cheapestOutlet) {
        if (cheapestNew != null && cheapestOutlet != null
                && !cheapestNew.currency().equals(cheapestOutlet.currency())) {
            throw new IllegalArgumentException("the outlet and new prices of one product are in one currency, got "
                    + cheapestOutlet.currency() + " and " + cheapestNew.currency());
        }
    }
}
