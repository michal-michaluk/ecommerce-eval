package shop.shopping.basket;

import java.util.List;
import java.util.Objects;
import java.util.stream.IntStream;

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

    boolean saysTheSameAs(Basket other) {
        Objects.requireNonNull(other, "other");
        return basketId.equals(other.basketId) && customerId.equals(other.customerId) && currency.equals(other.currency)
                && state == other.state && revision == other.revision
                && Objects.equals(lastHandover, other.lastHandover) && items.size() == other.items.size()
                && IntStream.range(0, items.size()).allMatch(at -> items.get(at).saysTheSameAs(other.items.get(at)));
    }
}
