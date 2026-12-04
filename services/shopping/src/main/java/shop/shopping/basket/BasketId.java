package shop.shopping.basket;

import java.util.Objects;
import java.util.UUID;

record BasketId(String value) {

    private static final String PREFIX = "B-";

    BasketId {
        Objects.requireNonNull(value, "value");
    }

    static BasketId minted() {
        return new BasketId(PREFIX + UUID.randomUUID().toString().substring(0, 8));
    }
}
