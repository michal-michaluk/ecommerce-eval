package shop.shopping.checkout;

import java.util.Optional;

interface CheckoutProcessRepository {

    Optional<CheckoutProcessEditor> get(String basketId);

    void save(CheckoutProcessEditor checkout);
}
