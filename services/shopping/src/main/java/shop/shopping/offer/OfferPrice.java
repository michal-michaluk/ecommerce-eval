package shop.shopping.offer;

import shop.shopping.money.Money;

/**
 * What an offer states about its price: the current amount, a prior one and a badge (element 04 {@code price}, RULE-3).
 *
 * <p>{@code current} is absent when the provider states no price — an offer may legally carry none — and absence is never
 * filled with zero, because zero is an amount a customer would be charged (Money RULE-8).
 *
 * <p>{@code prior} is the capture's {@code cena z 30 dni}, kept only when it may be shown: RULE-3 prints nothing for a prior
 * price equal to or lower than the current one, so a record carrying one could only be rendered by a view that re-checks the
 * rule, and the rule lives here. A prior price with no current price is refused for the same reason — a struck price is a
 * comparison and one side of it would be missing.
 *
 * <p><strong>RULE-3 is therefore decided by the projection, not by the view</strong> (element 04 RULE-3 guarantees that any
 * instance satisfies it, rather than leaving every view to filter). An adapter that reads a prior price which is no reduction
 * states none, the same way it maps the provider's own words onto the model's — the provider's superset is carried and the
 * page's rule is answered before the page exists.
 *
 * <p>{@code badge} is provider text such as {@code SMART}; an absent badge is not an error and renders nothing.
 *
 * <p>{@link Money} is the service's one money type and the two amounts are in one currency, because a comparison across
 * currencies is not a comparison (Money RULE-2).
 *
 * @param current the amount one unit is sold at now, absent when the provider states none
 * @param prior   the amount the offer was sold at before, present only when it is a reduction on {@code current}
 * @param badge   the provider's price badge, absent when it states none
 */
public record OfferPrice(Money current, Money prior, String badge) {

    public OfferPrice {
        ensurePriorIsAReduction(current, prior);
        if (badge != null && badge.isBlank()) {
            throw new IllegalArgumentException("a price badge is stated or absent, never blank");
        }
    }

    /** RULE-3 states the only prior price that is shown, so a record that carries one has already decided the rule. */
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

    /** A prior price is a comparison, so it needs a current price to compare with, in one currency (Money RULE-2). */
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
