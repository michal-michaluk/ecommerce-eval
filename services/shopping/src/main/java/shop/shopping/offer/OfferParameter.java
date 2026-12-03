package shop.shopping.offer;

/**
 * One row of the offer's parameter table — the entry type of element 04's provider section {@code parameters[]}, the capture's
 * {@code Parametry}.
 *
 * <p>It is the KB's {@code additionalProperty} pair ({@code property-detail-presentation.md:33}: a name and a value), carried
 * exactly as the provider states it: no unit is split off, no taxonomy is imposed, and the rows keep the provider's order because
 * that order is the table's (element 03 RULE-5 states the same for dimensions).
 *
 * @param name  the parameter's label as stated — never blank
 * @param value the parameter's value as stated
 */
public record OfferParameter(String name, String value) {

    public OfferParameter {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("a parameter row is named and none was stated");
        }
        if (value == null) {
            throw new IllegalArgumentException("the parameter " + name + " states no value");
        }
    }
}
