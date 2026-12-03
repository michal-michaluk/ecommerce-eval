package shop.shopping.delivery;

import java.util.Objects;

import shop.shopping.customer.Address;
import shop.shopping.money.Money;
import shop.shopping.error.ShoppingException;

/**
 * The one delivery of a checkout — the chosen method with the price it is charged and the single destination it goes to
 * (element 03 RULE-8, D21). One choice per checkout, covering the whole handover content, never one per seller shipment.
 *
 * <p>The price is the catalogue's configured amount, copied here so the re-pricing replaces the handover's {@code delivery}
 * with it (D16, element 08 RP-2); it is never computed and never re-read from the catalogue on a later read. The destination
 * is <em>either</em> a pick-up point <em>or</em> a postal address and never both — the split fulfilment refuses otherwise — and
 * the kind a client renders is derived from which one is present, so a second field can never disagree with the first
 * (element 04 RULE-3, element 06 RULE-7).
 *
 * @param methodCode the catalogue's opaque code, copied verbatim to {@code delivery.methodCode} (element 06 RULE-8)
 * @param price      the amount this method is charged, replacing the handover's delivery (D16)
 * @param location   the one destination of this method
 */
public record DeliveryChoice(String methodCode, Money price, Location location) {

    public DeliveryChoice {
        Objects.requireNonNull(methodCode, "methodCode");
        Objects.requireNonNull(price, "price");
        if (!namesOneDestination(location)) {
            throw new ShoppingException(ShoppingException.Error.DELIVERY_LOCATION_MISSING, methodCode);
        }
    }

    /** Whether the parcel goes to a pick-up point rather than to a postal address — element 09's M4, decided by the field. */
    public boolean goesToAPoint() {
        return location.pointId() != null;
    }

    /**
     * Whether the destination names exactly one place: a point id, or an address. Neither is element 09's {@code M4} refusal,
     * and both together is what fulfilment refuses, so the pair is refused here rather than stored as an ambiguity.
     */
    private static boolean namesOneDestination(Location location) {
        return location != null && (location.pointId() == null ^ location.address() == null);
    }

    /**
     * Where the parcel goes: a pick-up point's opaque id, or the recipient's postal address. Exactly one of the two is present
     * in a value the {@link DeliveryChoice} accepted.
     *
     * @param pointId the pick-up point, when the method is of kind {@code point}
     * @param address the postal address, when the method is of kind {@code address} — the recipient's own (RULE-6)
     */
    public record Location(String pointId, Address address) {
    }
}
