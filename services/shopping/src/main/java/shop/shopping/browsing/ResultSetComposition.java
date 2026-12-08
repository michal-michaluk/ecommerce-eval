package shop.shopping.browsing;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

record ResultSetComposition(int pageSize) {

    private static final int SEEDED_PAGE_SIZE = 60;

    ResultSetComposition {
        if (pageSize < 1) {
            throw new IllegalArgumentException("a page holds at least one item, got page_size " + pageSize);
        }
    }

    static ResultSetComposition defaultComposition() {
        return new ResultSetComposition(SEEDED_PAGE_SIZE);
    }

    ResultSet compose(ResultSetQuery query, ListedPage page) {
        Objects.requireNonNull(query, "query");
        Objects.requireNonNull(page, "page");
        int usedPageSize = query.pageSize() == null ? pageSize : query.pageSize();
        int pages = ResultSet.pagesOf(page.total(), usedPageSize);
        SortKey sort = SortKey.of(query.sort());
        ResultSetState state = stateOf(query, sort, page.total(), pages);
        List<ResultItem> items = state.refused() ? List.of() : rowsOf(page.offers());
        return new ResultSet(query.query(), page.total(), query.page(), usedPageSize, pages, sort,
                page.facets(), query.applied(), items, items.size(), state);
    }

    private static ResultSetState stateOf(ResultSetQuery query, SortKey sort, int total, int pages) {
        if (total == 0) {
            return ResultSetState.error_no_results;
        }
        if (query.page() > pages) {
            return ResultSetState.refused_page_out_of_range;
        }
        return sort.appliedTo(query.sort()) ? ResultSetState.listed : ResultSetState.listed_default_order;
    }

    private static List<ResultItem> rowsOf(List<ListedPage.Offer> offers) {
        List<ResultItem> rows = new ArrayList<>(offers.size());
        for (int index = 0; index < offers.size(); index++) {
            rows.add(rowOf(index + 1, offers.get(index)));
        }
        return rows;
    }

    private static ResultItem rowOf(int position, ListedPage.Offer offer) {
        return new ResultItem(offer.offerNumber(), position, offer.title(), null, null, offer.price(),
                offer.availability(), null, null);
    }
}
