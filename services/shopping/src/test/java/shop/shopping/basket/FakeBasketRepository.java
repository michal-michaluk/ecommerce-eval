package shop.shopping.basket;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import shop.shopping.error.ShoppingException;
import shop.shopping.customer.CustomerId;

class FakeBasketRepository implements BasketRepository {

    final Map<String, BasketEditor> baskets = new LinkedHashMap<>();
    final List<String> saved = new ArrayList<>();
    final List<DomainEvent> emitted = new ArrayList<>();
    private BasketEditor winner;

    @Override
    public Optional<BasketEditor> get(String basketId) {
        return Optional.ofNullable(baskets.get(basketId));
    }

    @Override
    public Optional<BasketEditor> findActiveFor(CustomerId customerId) {
        return baskets.values().stream()
                .filter(basket -> basket.toSnapshot().customerId().equals(customerId))
                .filter(basket -> basket.toSnapshot().isActive())
                .findFirst();
    }

    @Override
    public void save(BasketEditor basket) {
        if (winner != null) {
            baskets.put(winner.basketId.value(), winner);
            winner = null;
            throw new ShoppingException(ShoppingException.Error.CONCURRENT_MODIFICATION, basket.basketId.value());
        }
        emitted.addAll(basket.events);
        basket.events.clear();
        baskets.put(basket.basketId.value(), basket);
        saved.add(basket.basketId.value());
    }

    void loseTheCreateTo(BasketEditor anotherRequest) {
        winner = anotherRequest;
    }

    BasketEditor stored(BasketId basketId) {
        return baskets.get(basketId.value());
    }
}
