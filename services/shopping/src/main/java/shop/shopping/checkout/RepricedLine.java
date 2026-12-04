package shop.shopping.checkout;

import java.util.Objects;

import shop.shopping.money.Money;

record RepricedLine(
        String offerId,
        String productNumber,
        String name,
        String seller,
        int quantity,
        Money handoverPrice,
        Money currentPrice,
        Money discount,
        Money lineTotal,
        State state) {

    RepricedLine {
        if (offerId == null || offerId.isBlank()) {
            throw new IllegalArgumentException("a repriced line names no offerId");
        }
        Objects.requireNonNull(seller, "seller");
        Objects.requireNonNull(handoverPrice, "handoverPrice");
        Objects.requireNonNull(currentPrice, "currentPrice");
        Objects.requireNonNull(discount, "discount");
        Objects.requireNonNull(lineTotal, "lineTotal");
        Objects.requireNonNull(state, "state");
    }

    enum State {
        repriced,
        stale,
        unavailable
    }
}
