package shop.shopping.order;

import shop.shopping.customer.Address;
import shop.shopping.error.ShoppingException;

/**
 * Where the parcel goes: a pick-up point, or a postal address, and never both (element 06 RULE-7,
 * {@code DeliveryLocation.java:16-28} on the receiving side).
 *
 * <p>{@code kind} is the wire name fulfilment enumerates, and each kind admits exactly one of the two payloads: {@code PICKUP_POINT}
 * carries {@code pointId} and no address, {@code ADDRESS} carries an address and no {@code pointId}. The kind is stated rather than
 * derived from which payload happens to be present, because the digest of the order covers it — a point written as an address is a
 * different order (RULE-1) — and because a field that can disagree with another is one field too many.
 *
 * <p>The address is the recipient's own (element 05 RULE-6): one address serves delivery and invoicing, so the order copies it
 * twice and invents no second address concept.
 *
 * @param kind    the destination's kind, spelled as fulfilment spells it
 * @param pointId the pick-up point, present exactly when the kind is {@code PICKUP_POINT}
 * @param address the postal address, present exactly when the kind is {@code ADDRESS}
 */
public record OrderLocation(Kind kind, String pointId, Address address) {

    public OrderLocation {
        if (kind == null) {
            throw new ShoppingException(ShoppingException.Error.ORDER_INCOMPLETE, "delivery.location.kind");
        }
        switch (kind) {
            case PICKUP_POINT -> ensureThePointIsNamed(pointId, address);
            case ADDRESS -> ensureTheAddressIsNamed(pointId, address);
        }
    }

    private static void ensureThePointIsNamed(String pointId, Address address) {
        if (pointId == null || pointId.isBlank() || address != null) {
            throw new ShoppingException(ShoppingException.Error.ORDER_INCOMPLETE, "delivery.location.pointId");
        }
    }

    private static void ensureTheAddressIsNamed(String pointId, Address address) {
        if (address == null || pointId != null) {
            throw new ShoppingException(ShoppingException.Error.ORDER_INCOMPLETE, "delivery.location.address");
        }
    }

    /** The two destinations fulfilment accepts, in its own spelling — the checkout translates them once, here (element 04 RULE-3). */
    public enum Kind {
        PICKUP_POINT,
        ADDRESS
    }
}
