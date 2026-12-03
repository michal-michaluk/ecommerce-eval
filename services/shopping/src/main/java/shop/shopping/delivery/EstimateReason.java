package shop.shopping.delivery;

import shop.shopping.offer.ItemAvailability;

/**
 * Why a shipment has no date — the closed five of D20 and element 07 RULE-6, and the whole of what an absent date may say.
 *
 * <p>Each constant's name <em>is</em> the code the prove document states in its {@code reason} column — {@code OUT_OF_STOCK},
 * {@code UNAVAILABLE}, {@code CUSTOM_ORDER}, {@code NO_LEG_DATA}, {@code NO_CUTOFF_CONFIGURED} — so a client, a log or a test
 * names the same five words and no sixth is invented (D15, D20). The order is the document's own and carries no precedence: which
 * reason a shipment gets is decided by {@link DeliveryEstimate} in the order its checks run, never by this declaration.
 *
 * <p>Two of the five belong to a line rather than to the shipment ({@code OUT_OF_STOCK}, {@code UNAVAILABLE}) and travel with the
 * offer number that carries them ({@link BlockedItem}); the other three belong to the shipment as a whole — made to order, a lane
 * configured nowhere, a warehouse with no cut-off.
 *
 * <p>{@link #of} is the one translation from the provider's availability vocabulary into this one, and it exists so the mapping is
 * stated once: an item's two blocking states are the shipment's first two reasons, and an available line is not a reason at all.
 */
public enum EstimateReason {

    /** A line the warehouse has none of: stock is the delay, and the offer is otherwise fine (D21). */
    OUT_OF_STOCK,

    /** A line whose offer is withdrawn: nothing will be dispatched for it whatever the calendar says (D21). */
    UNAVAILABLE,

    /** The shipment is made to order, so no lane's transit applies to it at all. */
    CUSTOM_ORDER,

    /** No transit row is configured for the shipment's {@code carrier × service × delivery_zone} (element 08 RULE-1). */
    NO_LEG_DATA,

    /** No cut-off is configured for the shipment's {@code warehouse × carrier × service} (element 08 RULE-2). */
    NO_CUTOFF_CONFIGURED;

    /**
     * The reason a blocked line states — {@link #OUT_OF_STOCK} for an offer out of stock, {@link #UNAVAILABLE} for a withdrawn
     * one.
     *
     * <p>An {@code available} line is never a reason and never reaches this factory: the caller asks only about the lines
     * {@link ItemAvailability#allowsHandOff()} refuses, so the case is answered as the programming error it is rather than
     * silently mapped onto one of the two blocking reasons.
     *
     * @param availability the provider's availability of one line
     * @return the reason that line blocks the shipment's date with
     */
    static EstimateReason of(ItemAvailability availability) {
        return switch (availability) {
            case outOfStock -> OUT_OF_STOCK;
            case unavailable -> UNAVAILABLE;
            case available -> throw new IllegalArgumentException(
                    "an available line blocks no date, so it has no reason, got " + availability);
        };
    }
}
