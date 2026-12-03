package shop.shopping.browsing;

import java.util.Objects;

/**
 * One facet the customer selected — the group and the value, and no count: what was applied is the request's fact, what it
 * narrowed the set to is the provider's ({@link Facet}).
 *
 * <p>It is carried back in {@link ResultSet#applied()} so the client never reconstructs the selection from its own URL
 * (element 11 RULE-1): the chips row and the {@code 404 NO_RESULTS} of element 11 RULE-2 both read it from the answer.
 *
 * @param group the facet's group, named as the query parameter named it ({@code Stan})
 * @param value the selected value within that group ({@code nowe})
 */
record AppliedFacet(String group, String value) {

    AppliedFacet {
        Objects.requireNonNull(group, "group");
        Objects.requireNonNull(value, "value");
        if (group.isBlank() || value.isBlank()) {
            throw new IllegalArgumentException("an applied facet names a group and a value, got " + group + "/" + value);
        }
    }
}
