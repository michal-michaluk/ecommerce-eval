package shop.shopping.browsing;

import java.util.Objects;

record AppliedFacet(String group, String value) {

    AppliedFacet {
        Objects.requireNonNull(group, "group");
        Objects.requireNonNull(value, "value");
        if (group.isBlank() || value.isBlank()) {
            throw new IllegalArgumentException("an applied facet names a group and a value, got " + group + "/" + value);
        }
    }
}
