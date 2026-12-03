package shop.shopping.offer;

/**
 * Whether an offer may be handed to the basket — the whole availability vocabulary a page carries (D9).
 *
 * <p>Three states and no fourth: {@code available} offers the hand-off, {@code outOfStock} refuses it and says why, and
 * {@code unavailable} refuses it because the offer is gone (element 04 RULE-4). No count is part of this type and none may be
 * added: how many units the warehouse holds is {@link OfferStock}, and D9 keeps that off the page — a quantity capped by stock
 * is a reservation, and no read reserves anything (basket R6).
 *
 * <p>It is not {@link Availability}: that type is the basket's decision — an outcome with its reason and its staleness — while
 * this one is the closed enumeration the capture's {@code offers.availability} names, and it holds no reason because the
 * provider states none. The two stay apart until element 13 retires the decision type.
 *
 * <p>The constants are the provider's own spelling — {@code "available"}, {@code "outOfStock"}, {@code "unavailable"} in element
 * 09 §Contract — so an adapter maps the wire name and no second vocabulary is translated.
 */
public enum ItemAvailability {

    available,
    outOfStock,
    unavailable;

    /**
     * Whether the offer may be handed to the basket — the one state that may (element 04 RULE-4).
     *
     * @return {@code true} for {@link #available} only
     */
    public boolean allowsHandOff() {
        return this == available;
    }
}
