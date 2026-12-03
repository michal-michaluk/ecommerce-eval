package shop.shopping.browsing;

import java.util.List;
import java.util.Objects;

/**
 * Element 05: one listing or one query answer as a value — which offers, in which order, on which page, with the facet counts that
 * produced it, and which of {@link ResultSetState}'s four states the answer is in.
 *
 * <p>Element 01's category surface and element 02's query surface render this same object — one body, no view-specific field, so the
 * two surfaces cannot drift apart (element 10 RULE-1) — and only {@link #query()} differs between them: {@code null} for a category
 * listing, the customer's text for a search.
 *
 * <p><strong>The paging arithmetic and the refusals are ours, not the provider's.</strong> The provider states a set and the page it
 * answered and no page arithmetic at all (element 09 RULE-6). {@code page_size} is configuration, seeded at 60, and a request may
 * override it; {@link #pages()} is derived from the total and the size that was used ({@link #pagesOf}) so the number the customer
 * reads and the number the pager walks are the same one. A page past the end is refused — {@link ResultSetState#refused_page_out_of_range}
 * — and never clamped to the last page, because a clamp answers a question nobody asked (RULE-1, element 10 RULE-2). The capture's
 * {@code 2 000 ofert} beside {@code 1 z 6} cannot both be true; {@code 1 z 6} is a rendering artefact and {@code 34} of 60 is the
 * answer this object derives.
 *
 * <p><strong>What the answer states is a closed set of facts about itself.</strong> A total and a set of facet counts are the
 * provider's and are never recomputed here (RULE-2); the applied facets are the request's, echoed so the client reconstructs nothing
 * (element 11 RULE-1); the rows are the products this page carries, numbered from 1; and {@link #itemCount()} is how many of them
 * there are — a fact of its own on the wire, so a client may read the count without the rows, and one the invariant below keeps
 * exactly equal to the rows listed, because a count that has drifted from them is the bug the two fields exist to catch.
 *
 * @param query     the query text, {@code null} for a category listing
 * @param total     how many offers the set holds — the count surfaced to the customer ({@code 2 000 ofert})
 * @param page      the page this answer is about, counted from 1 — the page that was asked for, also when it was refused
 * @param pageSize  the page size this answer used: the deployment's, or the request's override (element 10 RULE-5)
 * @param pages     how many pages the set has at this page size, {@code ceil(total / page_size)}
 * @param sort      the order the answer is in — the request's, or the default it fell back to (RULE-5)
 * @param facets    the facet counts of the set, each the provider's own number
 * @param applied   the facets the customer selected, echoed from the request
 * @param items     the rows of this page, in the order the answer is sorted in, empty for an absence
 * @param itemCount how many items this page carries — exactly the rows listed
 * @param state     which of the four states the answer is in
 */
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

    /**
     * {@code ceil(total / page_size)} — RULE-1's one arithmetic, computed here so the answer's own invariant and the composition
     * that builds it cannot disagree about how many pages a set has.
     *
     * @param total    how many offers the set holds, never negative
     * @param pageSize how many offers a page carries, at least 1
     * @return how many pages the set has, 0 for an empty set
     */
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
