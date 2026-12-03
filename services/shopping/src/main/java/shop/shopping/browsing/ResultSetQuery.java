package shop.shopping.browsing;

import java.util.List;

/**
 * One question asked of a listing, before the provider has answered it: the query text, the page, the page size the request states,
 * the sort key in the request's own words, and the facets the customer selected.
 *
 * <p><strong>The request is the contract's own shape.</strong> A category listing states no query ({@code null}) and a search states
 * one; a page is counted from 1 and a request naming none asks for the first; {@code page_size} is absent unless the request
 * overrides the deployment's seeded 60, which is why it is an {@link Integer} and not an {@code int} — the answer states the size
 * that was used, and it can only do that if "the request named none" survives to the composition (element 10 RULE-5).
 *
 * <p><strong>The sort key is a word, not a {@link SortKey}.</strong> A request may name an order this slice does not know
 * ({@code most-liked}), and it is element 05's composition — not this record — that falls back to
 * {@link SortKey#defaultKey()} and says so in {@link ResultSetState#listed_default_order} (RULE-5). Typing the component as
 * {@code SortKey} would lose the word before it could be judged.
 *
 * @param query    the query text, {@code null} for a category listing and never blank when stated
 * @param page     the page asked for, counted from 1
 * @param pageSize the page size the request overrides the deployment's with, absent when it states none
 * @param sort     the sort key in the request's own words, absent when it states none
 * @param applied  the facets the customer selected, in the request's order, empty for none
 */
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
