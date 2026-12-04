package shop.shopping.offer;

import shop.shopping.money.Money;

public record OfferPrice(Money current, Money prior, String badge) {

    public OfferPrice {
        ensurePriorIsAReduction(current, prior);
        if (badge != null && badge.isBlank()) {
            throw new IllegalArgumentException("a price badge is stated or absent, never blank");
        }
    }

    private static void ensurePriorIsAReduction(Money current, Money prior) {
        if (prior == null) {
            return;
        }
        ensurePriorIsComparable(current, prior);
        if (prior.amount() <= current.amount()) {
            throw new IllegalArgumentException("a prior price of " + prior + " is no reduction on " + current
                    + " and would print nothing");
        }
    }

    private static void ensurePriorIsComparable(Money current, Money prior) {
        if (current == null) {
            throw new IllegalArgumentException("a prior price of " + prior + " names no current price");
        }
        if (!current.currency().equals(prior.currency())) {
            throw new IllegalArgumentException("a price and its prior price are in one currency, got "
                    + prior.currency() + " and " + current.currency());
        }
    }
}
