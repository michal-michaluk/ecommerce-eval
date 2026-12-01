package shop.shopping.checkout;

import java.util.List;
import java.util.Optional;

import shop.shopping.delivery.DeliveryMethod;

/**
 * The delivery catalogue of the checkout (element 04 §Behaviour, D3, D47) — the configured, version-free list of methods a
 * customer may choose, read through this one port.
 *
 * <p>{@link #methods()} answers the <em>enabled</em> entries in configured order, which is the order the client renders; it
 * never holds a choice, never pre-selects one (RULE-10) and never freezes a snapshot (RULE-9). A deployment that states no
 * catalogue offers none — an empty list, never a defaulted method. {@link #method(String)} answers the entry a code names, and
 * answers {@link Optional#empty()} for a code that is unknown or configured switched off — never a default, and never a second
 * "disabled" state to render (RULE-7).
 */
interface DeliveryMethods {

    /**
     * The entries a customer may choose from, in configured order.
     *
     * @return the enabled entries in configured order, empty when the deployment states none
     */
    List<DeliveryMethod> methods();

    /**
     * The one entry a code names.
     *
     * @param code the opaque code a client supplied (RULE-1)
     * @return that entry, or empty when the code is not configured or is switched off (RULE-7)
     */
    Optional<DeliveryMethod> method(String code);
}
