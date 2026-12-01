package shop.shopping.offer;

import java.time.Instant;
import java.util.Objects;

import shop.shopping.offer.Availability;
import shop.shopping.money.Money;

/**
 * Element 14 §Port: one offer as the catalogue answered about it — the price it is sold at now, the flattened discount, what it
 * is called and what product number it carries, stamped with the instant the answer was obtained.
 *
 * <p>The pair {@code currentPrice}/{@code discount} is the flattened snapshot a re-priced line replaces its handover price with
 * (element 08 B-1, D31, basket HAND-5): {@code currentPrice} is the amount one unit is charged and {@code discount} is the
 * amount reported beside it, never a discount rule and never re-derived from one (basket 03 RULE-8, D22). No line total, no
 * difference and no total is computed here — element 08 owns that arithmetic (§Formula) and this record only states what was
 * read.
 *
 * <p>{@code productNumber} is the catalogue's identifier in this port's vocabulary (D39, answers Q21): fulfilment's own line
 * requires exactly that name ({@code OrderLine.productNumber}), so a provider that spells it otherwise is mapped at the adapter
 * and never here. It and {@code name} are absent when the read did not answer, and nobody fabricates them: element 12 needs both
 * to compose a line ({@code 422 ORDER_INCOMPLETE} without them), so element 10 C5 refuses the confirm with
 * {@code OFFER_DETAILS_MISSING} — the one place this port can block a sale, and it blocks it before an order exists.
 *
 * <p>A read that failed describes no price either, so {@code currentPrice}, {@code discount} and {@code readAt} are absent
 * together and {@code availability} is {@link Availability#unreadable()} — {@code unavailable} with reason {@code notRead}
 * (element 14 §Failure, D52; basket 08 §Failure mapping: a failed read describes nothing). Zero would be a stated amount
 * ({@link Money} RULE-8) and an amount this port cannot know, so the answer states none, and element 08 keeps the handover's
 * pair for that line (element 08 B-2, RULE-3). {@code availability} is the {@code offer} package's own type, so this port adds
 * no second availability vocabulary and the client renders one.
 *
 * @param offerId       the offer this snapshot answers for — the identity a handover row is matched on
 * @param productNumber the catalogue's product identifier, absent when the read did not answer (D39); never blank
 * @param name          the catalogue's title, absent when the read did not answer; never blank
 * @param currentPrice  the amount one unit is charged now, of kind {@code charge}; absent on a read that failed
 * @param discount      the flattened discount of kind {@code discount}, never a rule; absent on a read that failed
 * @param availability  whether the offer can be sold, why, and whether the answer is stale
 * @param readAt        when the answer was obtained, one instant per read, absent on a read that failed (D52)
 */
public record OfferSnapshot(
        String offerId,
        String productNumber,
        String name,
        Money currentPrice,
        Money discount,
        Availability availability,
        Instant readAt) {

    public OfferSnapshot {
        if (offerId == null || offerId.isBlank()) {
            throw new IllegalArgumentException("a snapshot names no offerId");
        }
        Objects.requireNonNull(availability, "availability");
        ensureStated(productNumber, "productNumber", offerId);
        ensureStated(name, "name", offerId);
        ensureKind(currentPrice, Money.Kind.charge, offerId);
        ensureKind(discount, Money.Kind.discount, offerId);
        ensureOneAnswer(currentPrice, discount, readAt, offerId);
    }

    /**
     * An identifier is stated or absent, never blank: element 10 C5 reads absence as {@code OFFER_DETAILS_MISSING}, while a blank
     * one would post a line fulfilment answers {@code 422 ORDER_INCOMPLETE} for — so absence gets one spelling and not two.
     */
    private static void ensureStated(String value, String identifier, String offerId) {
        if (value != null && value.isBlank()) {
            throw new IllegalArgumentException("the " + identifier + " of " + offerId + " is blank");
        }
    }

    /**
     * One amount in one place: a charge stated where the discount belongs (or the reverse) is the double count element 08 and
     * element 11 both refuse, so it is refused here rather than added up later.
     */
    private static void ensureKind(Money amount, Money.Kind kind, String offerId) {
        if (amount != null && amount.kind() != kind) {
            throw new IllegalArgumentException("the " + kind + " of " + offerId + " is stated as " + amount.kind());
        }
    }

    /**
     * The record's one invariant: the pair and the instant are stated together or not at all, and both amounts are in one
     * currency. A failed read leaves all three absent; anything else would state a price nobody read.
     */
    private static void ensureOneAnswer(Money currentPrice, Money discount, Instant readAt, String offerId) {
        boolean priced = currentPrice != null;
        if (priced != (discount != null) || priced != (readAt != null)) {
            throw new IllegalArgumentException("the read of " + offerId
                    + " states its price, its discount and its instant together, or none of them");
        }
        if (priced && !currentPrice.currency().equals(discount.currency())) {
            throw new IllegalArgumentException("one offer is priced in one currency, got "
                    + currentPrice.currency() + " and " + discount.currency());
        }
    }
}
