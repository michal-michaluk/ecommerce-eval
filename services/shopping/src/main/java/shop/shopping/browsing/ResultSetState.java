package shop.shopping.browsing;

/**
 * What a result set is — the four states every golden of element 05 asserts, in the vocabulary
 * {@code prototypes/result-set.prove.md} spells: {@code listed}, {@code listed_default_order},
 * {@code refused_page_out_of_range}, {@code error_no_results}.
 *
 * <p><strong>Two of them are a page, two are an absence.</strong> {@code listed} is a page in the order the request asked for and
 * {@code listed_default_order} is a page in {@link SortKey#defaultKey()} because the request named an order this slice does not
 * know (RULE-5). {@code refused_page_out_of_range} is a page the set does not reach (RULE-1) and {@code error_no_results} is a
 * combination that matched nothing (RULE-3) — the answer states which, and the route is what turns them into a {@code 404}
 * (element 10 RULE-2, element 11 RULE-2). Stating the state here and the code there is deliberate: the model never chooses a
 * status, and the route never guesses a state.
 */
enum ResultSetState {

    listed,

    listed_default_order,

    refused_page_out_of_range,

    error_no_results;

    /**
     * Whether the answer states an absence instead of a page — the two states the routes answer with {@code 404}, and therefore
     * the two that carry no rows at all.
     *
     * @return true for {@link #refused_page_out_of_range} and {@link #error_no_results}, false for the two listed states
     */
    boolean refused() {
        return this == refused_page_out_of_range || this == error_no_results;
    }
}
