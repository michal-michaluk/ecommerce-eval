package shop.shopping.checkout;

import java.util.List;
import java.util.Optional;

import shop.shopping.delivery.DeliveryMethod;

interface DeliveryMethods {

    List<DeliveryMethod> methods();

    Optional<DeliveryMethod> method(String code);
}
