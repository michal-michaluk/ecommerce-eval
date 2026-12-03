package shop.shopping.browsing;

import java.util.Objects;

/**
 * One facet count of the set: the group, the value within it, and how many offers that value narrows the set to.
 *
 * <p>The count is the provider's own number and is never recomputed here (RULE-2, element 11 RULE-4): a listing that recounts its
 * facets from the page it carries would answer about 60 offers while claiming to count 2 000. A facet therefore narrows the set
 * by being applied to the request, not by being subtracted here — the twelve groups of the capture arrive already counted.
 *
 * @param group the facet's group, as the provider names it ({@code Stan}, {@code Cena (zł)}) — the page renames nothing
 * @param value the value within that group ({@code nowe}, {@code 25 zł do 50 zł})
 * @param count how many offers that value narrows the set to
 */
record Facet(String group, String value, int count) {

    Facet {
        Objects.requireNonNull(group, "group");
        Objects.requireNonNull(value, "value");
        if (group.isBlank() || value.isBlank()) {
            throw new IllegalArgumentException("a facet names a group and a value, got " + group + "/" + value);
        }
        if (count < 0) {
            throw new IllegalArgumentException("a facet count is a number of offers, never negative, got " + count);
        }
    }
}
