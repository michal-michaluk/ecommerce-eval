package shop.shopping.checkout;

import jakarta.validation.constraints.NotNull;

/**
 * Element 11 §4's command — element 03's {@code Confirm()} as the route carries it: the revision the page was rendered from and nothing
 * else.
 *
 * <p>{@code revision} is what makes "all that matching" true: a newer handover re-prices the checkout in place, so a page rendered from
 * an older one confirms content the customer never saw and is refused {@code 409 HANDOVER_STALE} (element 03 RULE-3, RULE-5, D25). A body
 * without it is the transport's {@code 400} and never a silently assumed "current", which is why the component is a {@code Long} and not a
 * primitive: an absent number would otherwise read as revision {@code 0} and answer {@code 409} for a body that said nothing.
 *
 * @param revision the revision of the handover the page showed, required
 */
record ConfirmCheckout(
        @NotNull(message = "a confirmation states the revision the page was rendered from") Long revision) {
}
