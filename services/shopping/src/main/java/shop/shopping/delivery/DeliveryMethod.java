package shop.shopping.delivery;

import java.util.List;
import java.util.Objects;

import shop.shopping.money.Money;

/**
 * One entry a customer may choose from — the whole of what a choice and a feasibility decision need (element 04 §Fields, D3,
 * D47).
 *
 * <p>The two amounts are <strong>configuration, never a computation</strong> (RULE-2, D32): {@code price} is what the
 * checkout charges and the only amount the re-pricing reads (D16), and {@code listPrice} is what the page strikes out beside
 * it, absent when the entry carries no strike — never a strike of {@code price} against itself and never derived from a rate,
 * a distance, a weight or a channel. {@code 0} is a valid configured price, an amount and never "unknown". Only {@code price}
 * carries money any further: neither amount enters the order (RULE-8).
 *
 * <p>{@code kind} is the one thing that decides whether a choice brings a point id or an address ({@link DeliveryMethodKind},
 * RULE-3); {@code code} is opaque and stable, never parsed and never reused once retired (RULE-1); {@code promise} is
 * configured wording and nothing is derived from it (RULE-6); {@code eligibilityContent} declares the content facts element
 * 09 may judge this entry on and holds no verdict — empty in the shipped configuration, because no material carries a size,
 * weight or category (RULE-5, Q10).
 *
 * <p>A method is living configuration with no version and no freeze: a changed price or name is in effect on the next read
 * (RULE-9). The catalogue holds no choice — exactly one method is chosen per checkout, in the aggregate (RULE-11, D21) — and
 * no entry is ever pre-selected (RULE-10).
 *
 * @param code               the opaque, stable identity fulfilment receives as {@code delivery.methodCode} (RULE-1)
 * @param name               the display text of the row (element 11 §1 {@code deliveryOptions[].name})
 * @param kind               the destination this method requires (RULE-3)
 * @param price              the amount the checkout charges, as configured (RULE-2)
 * @param listPrice          the amount the page strikes out beside {@code price}, {@code null} when the row shows no strike (D32)
 * @param enabled            whether the entry is offered at all; a switched-off entry is never answered by the port (RULE-7)
 * @param promise            the configured delivery wording shown beside the row (RULE-6)
 * @param eligibilityContent the content facts this entry may be judged on, empty for every shipped entry (RULE-5, Q10)
 */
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
