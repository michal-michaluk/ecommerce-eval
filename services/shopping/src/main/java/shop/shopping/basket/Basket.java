package shop.shopping.basket;

import java.util.List;

import shop.shopping.customer.CustomerId;
import shop.shopping.handover.LastHandover;

record Basket(
        BasketId basketId,
        CustomerId customerId,
        String currency,
        BasketState state,
        List<BasketItem> items,
        long revision,
        LastHandover lastHandover) {

    Basket {
        items = List.copyOf(items);
    }

    boolean isActive() {
        return state == BasketState.active;
    }
}
