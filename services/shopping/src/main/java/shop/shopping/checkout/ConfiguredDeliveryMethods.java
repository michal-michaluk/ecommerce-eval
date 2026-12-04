package shop.shopping.checkout;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

import shop.shopping.delivery.DeliveryMethod;

final class ConfiguredDeliveryMethods implements DeliveryMethods {

    private final List<DeliveryMethod> entries;

    ConfiguredDeliveryMethods(List<DeliveryMethod> entries) {
        this.entries = List.copyOf(Objects.requireNonNull(entries, "entries"));
    }

    @Override
    public List<DeliveryMethod> methods() {
        return entries.stream().filter(DeliveryMethod::enabled).toList();
    }

    @Override
    public Optional<DeliveryMethod> method(String code) {
        return methods().stream().filter(method -> method.code().equals(code)).findFirst();
    }
}
