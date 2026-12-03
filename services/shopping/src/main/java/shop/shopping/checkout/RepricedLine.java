package shop.shopping.checkout;

import java.util.Objects;

import shop.shopping.money.Money;

/**
 * One handover row re-priced against the offer read (element 08 §Output, D31, basket HAND-5): the price the basket showed beside
 * the price the catalogue answers now, with the state saying which of the two the line's money is computed from.
 *
 * <p>{@code handoverPrice} is always the handover row's {@code currentPrice} and is never overwritten — it is what the customer
 * was already shown, and a line's movement is read off it against {@code currentPrice}, never off a per-line difference
 * (RULE-8). {@code currentPrice} and {@code discount} are <strong>one observation</strong>: the snapshot's pair when the read
 * answered in the handover's currency, the handover's pair when it did not — a failed read states neither (D52), so the pair moves
 * together or not at all. {@code lineTotal} is {@code currentPrice × quantity} for a {@code repriced} line, the handover's own
 * total for a {@code stale} one, and {@code 0} for an {@code unavailable} one, which is the one amount a line no longer for sale
 * is worth (RULE-4).
 *
 * <p>{@code productNumber} and {@code name} come only with an answer about the offer (element 14 §Port), so a failed or a removed
 * read leaves both absent and that absence is what blocks the order (RULE-3, element 10 C5); an answer in another currency states
 * them and blocks nothing. A {@code repriced} line therefore always carries both, because only an answering read can state a price
 * in the handover's currency — the caller's blocked set fails closed should such a line ever arrive without them.
 *
 * <p><strong>{@code productNumber} is the provider's to state.</strong> The shared model carries the catalogue's
 * {@code identity.product_number} when the provider states one (element 04) and element 08's re-pricing falls back to the offer
 * number only when it does not, so a seeded offer's line carries its product number and an offer whose provider stated none still
 * composes a line. Nothing is invented for a read that did not answer: there both stay absent, which is what blocks the order.
 *
 * <p>{@code productValue} is never derived from these rows (RULE-1): the sum is the sum of the line totals, so a row that reports
 * a discount beside its price is reported and never re-subtracted (element 04 RULE-8, D5).
 *
 * @param offerId       the offer the handover selected — the identity an answer is matched on
 * @param productNumber the read's product number when the provider stated one, the offer's number when it stated none; absent
 *                      when the read did not answer
 * @param name          the catalogue's title, absent when the read did not answer
 * @param seller        the seller the shipment is grouped by, which the handover always states (element 08 §Inputs)
 * @param quantity      how many units the handover selected
 * @param handoverPrice what the basket showed one unit at, present on every line and never overwritten (RULE-8)
 * @param currentPrice  the amount one unit is charged now — the snapshot's or the handover's (B-1, B-2, B-3)
 * @param discount      the flattened discount reported beside {@code currentPrice}, of the same observation (B-1, D22)
 * @param lineTotal     {@code currentPrice} at {@code quantity}, the handover's own total, or {@code 0} when unavailable
 * @param state         which of the three answers this line is (RULE-2, RULE-8)
 */
record RepricedLine(
        String offerId,
        String productNumber,
        String name,
        String seller,
        int quantity,
        Money handoverPrice,
        Money currentPrice,
        Money discount,
        Money lineTotal,
        State state) {

    RepricedLine {
        if (offerId == null || offerId.isBlank()) {
            throw new IllegalArgumentException("a repriced line names no offerId");
        }
        Objects.requireNonNull(seller, "seller");
        Objects.requireNonNull(handoverPrice, "handoverPrice");
        Objects.requireNonNull(currentPrice, "currentPrice");
        Objects.requireNonNull(discount, "discount");
        Objects.requireNonNull(lineTotal, "lineTotal");
        Objects.requireNonNull(state, "state");
    }

    /**
     * What one line's re-pricing answer means — the state beside every price, never a missing number (element 08 §Output,
     * RULE-8).
     *
     * <p>Three states and no fourth (element 08 B-1…B-4, RULE-2): {@link #repriced} is the read that answered in the handover's
     * currency, so the read's price replaced the handover's; {@link #stale} is the answer that could not be used — a read that
     * obtained nothing usable (element 08 B-2, D52) or a price in another currency (B-3) — so the handover's pair is kept and
     * nothing moves; {@link #unavailable} is the offer that is not for sale, an explicit removal or an id nothing answered about
     * (B-4), so the line contributes {@code 0} and blocks the order (RULE-4).
     *
     * <p>The state carries the staleness, the blocked set carries the consequence: a {@code stale} line blocks only when the read
     * left no {@code productNumber}/{@code name} to compose an order line from (RULE-3), which an answer in another currency did
     * not (B-3), so nothing here decides whether the customer may pay.
     */
    enum State {
        repriced,
        stale,
        unavailable
    }
}
