package shop.shopping.checkout;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

import shop.shopping.delivery.DeliveryMethod;

/**
 * The delivery catalogue the deployment configures (element 04, D3, D47) — {@link DeliveryMethods} over the entries
 * {@link CheckoutConfiguration} read from the {@code checkout.delivery.*} block, the shipped entries being
 * {@code ALLEGRO_ONE_BOX} and {@code COURIER} and nothing else.
 *
 * <p>It answers configuration and decides nothing: each amount is the stated number in PLN fine units, so {@code 0} stays
 * {@code 0,00 zł} (RULE-2); {@code listPrice} is carried as stated and stays absent when the deployment states none, because no
 * strike is ever derived (D32); {@code kind} is carried as configured and is the only thing that decides a point from an
 * address (RULE-3); the promise is copied verbatim (RULE-6); the eligibility facts are declared, never judged (RULE-5). Nothing
 * is pre-selected and nothing is frozen (RULE-9, RULE-10), and an entry the deployment switches off is answered neither by the
 * list nor by its own code (RULE-7).
 */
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
