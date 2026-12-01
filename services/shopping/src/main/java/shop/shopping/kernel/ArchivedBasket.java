package shop.shopping.kernel;

import java.time.Instant;
import java.util.Objects;

/**
 * What the kernel's archive port carries: the basket an accepted order closed, the checkout that closed it and when
 * (element 03 RULE-11, Q-03-5).
 *
 * <p>It lives in {@code kernel/} because the checkout slice fills it and the basket slice reads it, and the state it names is the
 * basket's own {@code archived} — a member of a package-private enum the checkout cannot name. The three components are all the
 * closing needs and all of them already exist on the checkout's row, so nothing is minted for the crossing (D23, element 15
 * §Change list).
 *
 * @param basketId   the basket the order closed
 * @param checkoutId the checkout that reached {@code ordered} — its own identity, never published on the wire (D41)
 * @param orderedAt  the instant that checkout became {@code ordered}
 */
public record ArchivedBasket(String basketId, String checkoutId, Instant orderedAt) {

    public ArchivedBasket {
        Objects.requireNonNull(basketId, "basketId");
        Objects.requireNonNull(checkoutId, "checkoutId");
        Objects.requireNonNull(orderedAt, "orderedAt");
    }
}
