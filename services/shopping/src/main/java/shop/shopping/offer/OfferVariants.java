package shop.shopping.offer;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public record OfferVariants(List<String> attributes, List<String> selected, Integer offered) {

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

    public static OfferVariants singleVariant() {
        return new OfferVariants(List.of(), List.of(), null);
    }

    public boolean complete() {
        return selected.size() == attributes.size();
    }

    private static void ensureEachDimensionIsListedOnce(List<String> attributes) {
        if (new HashSet<>(attributes).size() != attributes.size()) {
            throw new IllegalArgumentException("a dimension is listed once, got " + attributes);
        }
    }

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
