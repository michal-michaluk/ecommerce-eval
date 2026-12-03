package shop.shopping.browsing;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Element 05's one place of assembly: a {@link ListedPage} of provider facts and a {@link ResultSetQuery} the customer asked
 * become the {@link ResultSet} both list surfaces render. Both are model types, so no model class names an adapter.
 *
 * <p><strong>Everything derived about paging is derived here, and only here.</strong> {@code page_size} is this composition's
 * configuration — seeded at the deployment's 60 ({@link #defaultComposition()}) and overridden when the request states its own
 * (element 10 RULE-5) — {@link ResultSet#pagesOf} turns the provider's total into a page count, and the page a request asks for is
 * placed against it: past the end it is {@link ResultSetState#refused_page_out_of_range} and the answer carries no rows, not the last
 * page's (RULE-1, element 10 RULE-2). Nothing of that arithmetic is read from the {@link ListedPage}, which states no page size and
 * no page count at all (element 09 RULE-6).
 *
 * <p><strong>The four states, in a stated precedence.</strong> A set with nothing in it is
 * {@link ResultSetState#error_no_results} — the combination matched nothing, whatever page was asked for (RULE-3, element 11 RULE-2);
 * then a page the set does not reach is refused; then an order the request named but this slice does not know is
 * {@link ResultSetState#listed_default_order} (RULE-5); and the rest is {@link ResultSetState#listed}. The order matters because two
 * of them can be true at once, and the earlier one is the more fundamental answer: page 5 of nothing is still nothing.
 *
 * <p><strong>The provider is echoed, never corrected.</strong> The total, the facet counts and each offer's price are the provider's
 * own numbers and are carried unchanged — a facet's count is the number it narrows the set to, not a recount of this page (RULE-2) —
 * while ordering changes no total at all (RULE-5). The query text is the request's, not the provider's echo: the answer belongs to the
 * question the customer typed, and a provider that echoes something shorter must not rename it.
 *
 * <p><strong>Rows are placed, not sliced.</strong> The provider was asked for a page and answered that page's offers, so the
 * composition numbers them from 1 ({@link ResultItem#position()}) and maps each one to one row — a second seller of the same product
 * is a count on that row and never a row of its own (RULE-6). The counts that a row carries and this page cannot state
 * ({@code photo}, {@code other_options}, {@code sellers}, {@code variants}) stay absent rather than being invented; element 09's
 * items carry a title, a price and an availability and nothing else.
 *
 * @param pageSize how many offers a page carries when the request states none — the deployment's configured size
 */
record ResultSetComposition(int pageSize) {

    /** The page size element 05 records as the seeded configuration: 2 000 offers at 60 per page is the capture's 34 pages. */
    private static final int SEEDED_PAGE_SIZE = 60;

    ResultSetComposition {
        if (pageSize < 1) {
            throw new IllegalArgumentException("a page holds at least one item, got page_size " + pageSize);
        }
    }

    /** The deployment's own composition: 60 offers a page until a request overrides it (element 10 RULE-5). */
    static ResultSetComposition defaultComposition() {
        return new ResultSetComposition(SEEDED_PAGE_SIZE);
    }

    /**
     * The answer to one request, from one page of provider facts.
     *
     * @param query what the customer asked for — the query, the page, the page size it overrides, the sort in its own words, the
     *              applied facets
     * @param page  the set and the page of offers the provider answered
     * @return the answer, in one of {@link ResultSetState}'s four states
     */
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
