package shop.shopping.basket;

import java.util.Optional;

import shop.shopping.customer.CustomerId;

interface BasketRepository {

    Optional<BasketEditor> get(String basketId);

    Optional<BasketEditor> findActiveFor(CustomerId customerId);

    void save(BasketEditor basket);
}
