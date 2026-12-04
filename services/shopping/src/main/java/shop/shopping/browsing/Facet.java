package shop.shopping.browsing;

import java.util.Objects;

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
