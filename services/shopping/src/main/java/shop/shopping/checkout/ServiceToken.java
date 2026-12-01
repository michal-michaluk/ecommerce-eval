package shop.shopping.checkout;

import java.time.Instant;

/**
 * One minted {@code SCOPE_shopping-service} token and the instant this service stops presenting it (element 12 §Obtaining the
 * scope, D45, Q13).
 *
 * <p>{@code usableUntil} is the token's own expiry <strong>minus</strong> a safety margin, never the expiry itself: a call that
 * starts a second before expiry must not present a token that expires while fulfilment is still reading the order, or a retry
 * that was safe by {@code orderHash} would answer {@code 401} for a reason nobody can see on the wire.
 *
 * @param value       the bearer the {@code Authorization} header carries, never logged and never stored outside this slice
 * @param usableUntil the instant the token stops being used, already inside its own expiry
 */
record ServiceToken(String value, Instant usableUntil) {

    /**
     * @param instant the instant to ask about, taken from the slice's one clock
     * @return whether the token may still be presented at that instant
     */
    boolean usableAt(Instant instant) {
        return instant.isBefore(usableUntil);
    }
}
