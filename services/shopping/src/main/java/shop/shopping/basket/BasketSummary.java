package shop.shopping.basket;

import java.util.Objects;

record BasketSummary(String basketId, BasketState state, String currency) {

    BasketSummary {
        Objects.requireNonNull(basketId, "basketId");
        Objects.requireNonNull(state, "state");
        Objects.requireNonNull(currency, "currency");
    }

    static BasketSummary of(Basket basket) {
        return new BasketSummary(basket.basketId().value(), basket.state(), basket.currency());
    }
}
