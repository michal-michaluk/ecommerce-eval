package shop.shopping.delivery;

/**
 * Where a delivery method takes the parcel: to a pick-up {@code point} or to a postal {@code address} (element 04 RULE-3,
 * D47).
 *
 * <p>This is the only thing deciding which location part a choice needs, and it is this catalogue's own vocabulary: element
 * 11 §2 and element 09 name the same two places, and fulfilment's {@code PICKUP_POINT} / {@code ADDRESS} are the spelling a
 * choice is translated into once, at the choice (element 04 RULE-3, {@code 11-checkout-http-api.md:127}).
 */
public enum DeliveryMethodKind {
    point,
    address
}
