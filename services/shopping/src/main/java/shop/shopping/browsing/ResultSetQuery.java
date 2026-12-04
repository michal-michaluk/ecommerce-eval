package shop.shopping.browsing;

import java.util.List;

record ResultSetQuery(String query, int page, Integer pageSize, String sort, List<AppliedFacet> applied) {

    ResultSetQuery {
        if (query != null && query.isBlank()) {
            throw new IllegalArgumentException("a query is either stated with text or absent, never blank");
        }
        if (page < 1) {
            throw new IllegalArgumentException("pages are counted from 1, got " + page);
        }
        if (pageSize != null && pageSize < 1) {
            throw new IllegalArgumentException("a page holds at least one item, got page_size " + pageSize);
        }
        applied = applied == null ? List.of() : List.copyOf(applied);
    }
}
