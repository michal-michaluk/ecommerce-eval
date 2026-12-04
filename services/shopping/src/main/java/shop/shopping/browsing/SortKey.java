package shop.shopping.browsing;

import java.util.stream.Stream;

enum SortKey {

    relevance,

    price_asc,

    price_desc,

    newest;

    static SortKey defaultKey() {
        return relevance;
    }

    static SortKey of(String stated) {
        return Stream.of(values()).filter(key -> key.named(stated)).findFirst().orElse(defaultKey());
    }

    boolean appliedTo(String stated) {
        return stated == null || stated.isBlank() || named(stated);
    }

    private boolean named(String stated) {
        return stated != null && name().equals(stated.strip());
    }
}
