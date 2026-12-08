package shop.shopping.delivery;

import java.util.List;
import java.util.Objects;

import shop.shopping.money.Money;

public record DeliveryMethod(
        String code,
        String name,
        DeliveryMethodKind kind,
        Money price,
        Money listPrice,
        boolean enabled,
        String promise,
        List<String> eligibilityContent) {

    public DeliveryMethod {
        Objects.requireNonNull(code, "code");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(price, "price");
        Objects.requireNonNull(promise, "promise");
        eligibilityContent = eligibilityContent == null ? List.of() : List.copyOf(eligibilityContent);
    }
}
