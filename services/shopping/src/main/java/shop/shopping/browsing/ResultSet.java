package shop.shopping.browsing;

import java.util.List;
import java.util.Objects;

record ResultSet(
        String query,
        int total,
        int page,
        int pageSize,
        int pages,
        SortKey sort,
        List<Facet> facets,
        List<AppliedFacet> applied,
        List<ResultItem> items,
        int itemCount,
        ResultSetState state) {

    ResultSet {
        Objects.requireNonNull(sort, "sort");
        Objects.requireNonNull(state, "state");
        facets = List.copyOf(Objects.requireNonNull(facets, "facets"));
        applied = List.copyOf(Objects.requireNonNull(applied, "applied"));
        items = List.copyOf(Objects.requireNonNull(items, "items"));
        if (page < 1) {
            throw new IllegalArgumentException("pages are counted from 1, got " + page);
        }
        ensureThePagesAreDerived(total, pageSize, pages);
        ensureTheItemCountIsTheRows(items, itemCount);
        ensureThePageIsWithinTheSet(state, page, pages);
        ensureAnAbsenceCarriesNoRows(state, items);
    }

    static int pagesOf(int total, int pageSize) {
        if (total < 0) {
            throw new IllegalArgumentException("a total is a number of offers, never negative, got " + total);
        }
        if (pageSize < 1) {
            throw new IllegalArgumentException("a page holds at least one item, got page_size " + pageSize);
        }
        return (total + pageSize - 1) / pageSize;
    }

    private static void ensureThePagesAreDerived(int total, int pageSize, int pages) {
        int derived = pagesOf(total, pageSize);
        if (pages != derived) {
            throw new IllegalArgumentException("pages is derived from the total and the page size: " + total
                    + " at " + pageSize + " is " + derived + " pages, not " + pages);
        }
    }

    private static void ensureTheItemCountIsTheRows(List<ResultItem> items, int itemCount) {
        if (itemCount != items.size()) {
            throw new IllegalArgumentException("item_count is how many items this page carries, so it is exactly the rows it "
                    + "lists: " + itemCount + " stated for " + items.size() + " rows");
        }
    }

    private static void ensureThePageIsWithinTheSet(ResultSetState state, int page, int pages) {
        if (!state.refused() && page > pages) {
            throw new IllegalArgumentException("a page the answer lists exists within the set, so page " + page
                    + " of " + pages + " is not " + state);
        }
    }

    private static void ensureAnAbsenceCarriesNoRows(ResultSetState state, List<ResultItem> items) {
        if (state.refused() && !items.isEmpty()) {
            throw new IllegalArgumentException("an answer stating " + state + " carries no rows, got " + items.size());
        }
    }
}
