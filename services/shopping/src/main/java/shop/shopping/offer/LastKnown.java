package shop.shopping.offer;

import java.util.Objects;

import shop.shopping.error.ShoppingException;
import shop.shopping.money.Money;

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
