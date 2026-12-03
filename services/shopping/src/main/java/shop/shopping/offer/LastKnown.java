package shop.shopping.offer;

import java.util.Objects;

import shop.shopping.error.ShoppingException;
import shop.shopping.money.Money;

/**
 * The offer as it was last read: what a basket row renders when the offer itself can no longer be read, and the prices the
 * handover crosses (RULE-8, HAND-5).
 *
 * <p>It lives in {@code offer/} because it is the offer's own content, kept beside the availability the decision answers:
 * the basket stores it, the handover crosses it, and nothing about it is the basket's opinion (element 02 RULE-8).
 *
 * @param title        the product title, one line in the row
 * @param picture      the one picture the row shows
 * @param currentPrice the offer's current price, one unit
 * @param discount     the offer's flattened discount of kind {@code discount}, zero when it carries none (D22)
 */
public record LastKnown(String title, String picture, Money currentPrice, Money discount) {

    public LastKnown {
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(picture, "picture");
        Objects.requireNonNull(currentPrice, "currentPrice");
        Objects.requireNonNull(discount, "discount");
        ensurePricesAreInOneCurrency(currentPrice, discount);
    }

    private static void ensurePricesAreInOneCurrency(Money currentPrice, Money discount) {
        if (!currentPrice.currency().equals(discount.currency())) {
            throw new ShoppingException(ShoppingException.Error.CURRENCY_MISMATCH,
                    discount.currency(), currentPrice.currency());
        }
    }
}
