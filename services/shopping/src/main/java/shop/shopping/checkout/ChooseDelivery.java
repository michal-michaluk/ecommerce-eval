package shop.shopping.checkout;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * Element 11 §2's command — element 03's {@code ChooseDelivery} as the route carries it: the one method the customer chose and the
 * destination fulfilment's own vocabulary names.
 *
 * <p>It is a type of this slice and not a shape of the controller, because the use case behind the route takes it (element 03
 * §Behaviour) and a domain-service signature may not be a transport's nested record. What the annotations state is the <em>shape</em>
 * the command needs to be one at all — a missing component is the transport's {@code 400}, never a {@code 422} — while every rule about
 * whether the choice is <em>allowed</em> is element 04's catalogue and element 09's decision ({@code METHOD_UNKNOWN},
 * {@code LOCATION_REQUIRED}, {@code CONTENT_NOT_ELIGIBLE}).
 *
 * @param methodCode one {@code methodCode} of {@code deliveryOptions[]}, required (element 04 RULE-1)
 * @param location   the one destination of that method, required
 */
record ChooseDelivery(
        @NotBlank(message = "a delivery choice names the method it chooses") String methodCode,
        @Valid @NotNull(message = "a delivery choice names the destination it delivers to") Location location) {

    /**
     * Where the parcel goes, in fulfilment's two names — never in the catalogue's {@code point}/{@code address}, because the option's
     * kind decides which field is needed and this one names the choice the customer made (element 04 RULE-3, element 06 RULE-7).
     *
     * <p>{@code pointId} is required for a {@code point} method and its absence there is <em>not</em> this record's {@code 400}: it is
     * element 09's {@code M4} answer, {@code 422 DELIVERY_LOCATION_MISSING} (element 11 §2).
     *
     * @param kind    {@code PICKUP_POINT} or {@code ADDRESS}, required
     * @param pointId the opaque point id, present for a {@code point} method and absent for an {@code address} one
     */
    record Location(
            @NotNull(message = "a destination is a PICKUP_POINT or an ADDRESS") Kind kind,
            String pointId) {
    }

    /** Fulfilment's two destination names, the only pair this command accepts (element 06 RULE-7). */
    enum Kind {
        PICKUP_POINT,
        ADDRESS
    }
}
