package shop.shopping.offer;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The variant dimensions an offer carries and the selection the provider states as current (element 04 {@code variants},
 * RULE-2).
 *
 * <p>A selection names exactly one offered value per dimension, written {@code "<dimension>#<value>"}, and this record refuses
 * the shapes a selection may not have: an entry without both halves, two entries for one dimension, and an entry for a
 * dimension the offer does not carry. A customer's own pick replaces the selection client-side and never mutates this object —
 * a new selection is a new object (RULE-6).
 *
 * <p>{@link #complete()} is the state RULE-2 asks about. A single-variant offer is the same question answered by zero dimensions
 * — no attributes and no selection is complete, and {@link #singleVariant()} states it — while a dimension left open is
 * incomplete and gets no price and no hand-off.
 *
 * <p>A dimension is listed once: two attributes with one name would count one dimension twice and make {@link #complete()}
 * answer about a denominator the page never shows, so the record refuses the repetition rather than owning an assumption.
 *
 * <p>RULE-2's third state, an <em>illegal</em> selection naming a value the offer does not carry, is unreachable from here: the
 * provider's per-dimension value list is not on the wire, only a count, so this record cannot tell two offered values of one
 * dimension apart and the refusal belongs to whoever accepts a customer's pick. What it can refuse, it does — a dimension
 * outside {@code attributes}.
 *
 * @param attributes the dimension names in the order the provider states them, empty for a single-variant offer
 * @param selected   one {@code "<dimension>#<value>"} entry per dimension the provider pre-selects, empty for none
 * @param offered    how many variants the offer carries — display only ({@code +3} in the capture) and never derived from
 *                   {@code attributes}, because it counts combinations while a dimension count does not
 */
public record OfferVariants(List<String> attributes, List<String> selected, Integer offered) {

    /** The separator RULE-2 spells a selection with, between the dimension and its value. */
    private static final char SEPARATOR = '#';

    public OfferVariants {
        attributes = attributes == null ? List.of() : List.copyOf(attributes);
        selected = selected == null ? List.of() : List.copyOf(selected);
        ensureEachDimensionIsListedOnce(attributes);
        ensureOneValuePerDimension(attributes, selected);
        if (offered != null && offered < 1) {
            throw new IllegalArgumentException("an offer carries at least one variant, got " + offered);
        }
    }

    /**
     * A single-variant offer: nothing to choose, stated as RULE-2 states it — complete with zero dimensions. The provider that
     * sends no variant block states no count either, so {@code offered} stays absent rather than becoming a {@code 1} nobody
     * read: this record carries the provider's facts, it does not compute them.
     *
     * @return the selection of an offer with no dimension to choose
     */
    public static OfferVariants singleVariant() {
        return new OfferVariants(List.of(), List.of(), null);
    }

    /**
     * Whether every dimension the offer carries holds a selected value — the single fact RULE-2 decides price and hand-off on.
     *
     * @return true when the selection is complete, including the zero-dimension case of a single-variant offer
     */
    public boolean complete() {
        return selected.size() == attributes.size();
    }

    private static void ensureEachDimensionIsListedOnce(List<String> attributes) {
        if (new HashSet<>(attributes).size() != attributes.size()) {
            throw new IllegalArgumentException("a dimension is listed once, got " + attributes);
        }
    }

    /**
     * The selection is one value per dimension and every dimension is one the offer carries, or the record is refused —
     * an incomplete selection is legal (RULE-2), a contradictory one is not.
     */
    private static void ensureOneValuePerDimension(List<String> attributes, List<String> selected) {
        Set<String> offered = new HashSet<>(attributes);
        Set<String> chosen = new HashSet<>();
        for (String entry : selected) {
            String dimension = dimensionOf(entry);
            if (!offered.contains(dimension)) {
                throw new IllegalArgumentException("the selection names the dimension " + dimension
                        + ", which the offer does not carry");
            }
            if (!chosen.add(dimension)) {
                throw new IllegalArgumentException("the dimension " + dimension + " holds two selected values");
            }
        }
    }

    private static String dimensionOf(String entry) {
        int separator = entry.indexOf(SEPARATOR);
        if (separator < 1 || separator == entry.length() - 1) {
            throw new IllegalArgumentException("a selection is \"<dimension>#<value>\", got " + entry);
        }
        String dimension = entry.substring(0, separator);
        if (dimension.isBlank() || entry.substring(separator + 1).isBlank()) {
            throw new IllegalArgumentException("a selection names a dimension and a value, got " + entry);
        }
        return dimension;
    }
}
