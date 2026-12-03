package shop.shopping.offer;

/**
 * The warehouse facts the delivery estimate needs — element 04 {@code fulfilment}.
 *
 * <p>{@code warehouse} is what the estimate resolves a cut-off and a transit lane by; absent means the estimate has no leg data
 * and says {@code NO_LEG_DATA} rather than guessing one (element 06 {@code reason}, element 07). A blank warehouse is refused,
 * because a blank identifier names no warehouse at all.
 *
 * <p>{@code customOrder} is a primitive because element 04 gives it no third state: {@code true} means no lane transit applies —
 * the item is made or procured to order — and this model reads {@code false} and an absent field alike as the standard lane
 * applying. The contrast is the same table's {@code brand.verified}, which is explicitly annotated "{@code false} means <em>not
 * verified</em>, not <em>unknown</em>" and therefore carried as a {@link Boolean}: element 04 says where an absence is a fact of
 * its own, and says it nowhere for this one.
 *
 * @param warehouse   the warehouse the offer ships from, absent when the provider names none
 * @param customOrder whether the item is a custom order, which no lane transit applies to
 */
public record OfferFulfilment(String warehouse, boolean customOrder) {

    public OfferFulfilment {
        if (warehouse != null && warehouse.isBlank()) {
            throw new IllegalArgumentException("a warehouse is named or absent, never blank");
        }
    }
}
