package shop.shopping.browsing;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;

import shop.shopping.error.ShoppingException;
import shop.shopping.money.Money;
import shop.shopping.offer.ItemAvailability;

/**
 * The body of both list routes: element 05's {@link ResultSet} as the wire carries it, one field per key the goldens state.
 *
 * <p><strong>One view for the two surfaces.</strong> Element 10 RULE-1 makes the category listing and the query answer the same
 * object with no view-specific field, so element 02 renders exactly what element 01 does and the two lists cannot drift apart;
 * only {@code query} differs — {@code null} for a category, the customer's text for a search (element 05). A second view per route
 * is the defect that rule names.
 *
 * <p><strong>The two refusals are answered here, and only here.</strong> {@link ResultSetState} keeps a state and never a status
 * (its own javadoc states the split), so one place turns the two refusing states into the two codes element 05 states:
 * {@code PAGE_OUT_OF_RANGE} carrying the page that was asked for and the count the set holds, so a client can walk back to a page
 * that exists, and {@code NO_RESULTS} carrying the facets the query applied, so the page offers the way back element 02 RULE-1
 * shows (RULE-1, RULE-3; element 10 RULE-2, element 11 RULE-2). It sits here rather than in each controller because both routes
 * answer this one record and two copies of the switch would be two chances to disagree.
 *
 * <p><strong>Nothing is invented and nothing is recomputed.</strong> The total, the facet counts and each row's price are the
 * provider's own numbers (RULE-2), {@code page_size} and {@code pages} are the composition's (RULE-1) and {@code item_count} is the
 * number of rows this page carries, kept beside them as its own field.
 *
 * @param query     the query text, {@code null} for a category listing
 * @param total     how many offers the set holds — the count surfaced to the customer
 * @param page      the page this answer is about, counted from 1
 * @param pageSize  the page size this answer used: the deployment's, or the request's override
 * @param pages     how many pages the set has at this page size
 * @param sort      the order the answer is in — the request's, or the default it fell back to
 * @param facets    the facet counts of the set, each the provider's own number
 * @param applied   the facets the customer selected, echoed so the client reconstructs nothing
 * @param items     the rows of this page, in the order the answer is sorted in
 * @param itemCount how many items this page carries — exactly the rows listed
 * @param state     which of the four states the answer is in — {@code listed} or {@code listed_default_order} on a body, because
 *                  the two refusals leave as {@link ShoppingException}
 */
record ResultSetView(
        String query,
        int total,
        int page,
        @JsonProperty("page_size") int pageSize,
        int pages,
        SortKey sort,
        List<FacetView> facets,
        List<AppliedView> applied,
        List<ItemView> items,
        @JsonProperty("item_count") int itemCount,
        ResultSetState state) {

    /**
     * The answer one route sends: the body for a page, and the contract's refusal for an absence.
     *
     * @param answer what the composition decided
     * @return the body of a listed answer, in either of its two orders
     * @throws ShoppingException {@code PAGE_OUT_OF_RANGE} or {@code NO_RESULTS}, with the values the client branches on
     */
    static ResultSetView of(ResultSet answer) {
        if (answer.state().refused()) {
            throw refusalOf(answer);
        }
        return new ResultSetView(answer.query(), answer.total(), answer.page(), answer.pageSize(), answer.pages(),
                answer.sort(), facetsOf(answer.facets()), appliedOf(answer.applied()), itemsOf(answer.items()),
                answer.itemCount(), answer.state());
    }

    private static ShoppingException refusalOf(ResultSet answer) {
        return answer.state() == ResultSetState.refused_page_out_of_range
                ? new ShoppingException(ShoppingException.Error.PAGE_OUT_OF_RANGE, answer.page(), answer.pages())
                : new ShoppingException(ShoppingException.Error.NO_RESULTS, appliedOf(answer.applied()));
    }

    private static List<FacetView> facetsOf(List<Facet> facets) {
        return facets.stream().map(FacetView::of).toList();
    }

    private static List<AppliedView> appliedOf(List<AppliedFacet> applied) {
        return applied.stream().map(AppliedView::of).toList();
    }

    private static List<ItemView> itemsOf(List<ResultItem> items) {
        return items.stream().map(ItemView::of).toList();
    }

    /**
     * One facet count as the wire carries it — the group, the value and the provider's own count (RULE-2).
     *
     * @param group the facet's group, as the provider names it
     * @param value the value within that group
     * @param count how many offers that value narrows the set to
     */
    record FacetView(String group, String value, int count) {

        static FacetView of(Facet facet) {
            return new FacetView(facet.group(), facet.value(), facet.count());
        }
    }

    /**
     * One facet the customer selected, in the shape element 11 RULE-1 echoes it in: what was applied is the request's fact, and it
     * travels back so the chips row and the {@code NO_RESULTS} refusal read it from the answer.
     *
     * @param group the facet's group
     * @param value the selected value within that group
     */
    record AppliedView(String group, String value) {

        static AppliedView of(AppliedFacet applied) {
            return new AppliedView(applied.group(), applied.value());
        }
    }

    /**
     * One row of a listing — a product, not an offer: which offer it links to, its place on the page and the must-shows of RULE-4
     * element 05 states, the two counts that keep a second seller and a variant dimension on this row instead of beside it
     * (RULE-4, RULE-6), and the availability the basket's hand-off is decided on.
     *
     * <p>An absent fact stays absent rather than becoming a zero or a {@code false}: the provider's page states no photo, no rating
     * and no quick-view, so a row reports what it has (element 09's items carry a number, a title, an amount and a state). The price
     * is the service's one money type, exactly as the basket and the checkout publish it (basket D34, D50).
     *
     * @param offerNumber  the offer this row links to — the page element 03 is read by
     * @param position     the row's place on the page, counted from 1
     * @param title        the concise title the row shows
     * @param photo        whether the row shows a photo, absent when none is stated
     * @param otherOptions whether the row hints that other options exist, absent when none is stated
     * @param price        the offer's amount, absent when none is stated
     * @param availability whether the row's offer may be handed to the basket, absent when no state is stated
     * @param sellers      how many offers of this product the listing counts, absent when none is stated
     * @param variants     how many variants the product carries, absent when none is stated
     */
    record ItemView(
            @JsonProperty("offer_number") String offerNumber,
            int position,
            String title,
            Boolean photo,
            @JsonProperty("other_options") Boolean otherOptions,
            Money price,
            ItemAvailability availability,
            Integer sellers,
            Integer variants) {

        static ItemView of(ResultItem item) {
            return new ItemView(item.offerNumber(), item.position(), item.title(), item.photo(), item.otherOptions(),
                    item.price(), item.availability(), item.sellers(), item.variants());
        }
    }
}
