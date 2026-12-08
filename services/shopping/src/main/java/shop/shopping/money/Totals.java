package shop.shopping.money;

import java.util.Objects;

public record Totals(
        Money productValue,
        Money discountValue,
        Money delivery,
        Money totalWithDelivery) {

    public Totals {
        Objects.requireNonNull(productValue, "productValue");
        Objects.requireNonNull(discountValue, "discountValue");
        Objects.requireNonNull(delivery, "delivery");
        Objects.requireNonNull(totalWithDelivery, "totalWithDelivery");
    }
}
