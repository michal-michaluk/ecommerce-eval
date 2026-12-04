package shop.shopping.browsing;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import shop.shopping.delivery.DeliveryRates;
import shop.shopping.error.ShoppingException;
import shop.shopping.offer.OfferContent;

/**
 * The browsing slice's three use cases, one method each: element 10's listing, element 11's query and element 12's page. The
 * handlers above it bind a route, a scope and two numeric parameters and decide nothing else — a validator the framework applies
 * before this class is reached — so the slice keeps one place where a request becomes an answer.
 *
 * <p><strong>It reads and composes, and refuses only what its elements state.</strong> {@code PAGE_OUT_OF_RANGE} and
 * {@code NO_RESULTS} are element 05's composition's (RULE-1, RULE-3), {@code QUERY_REQUIRED} is element 11's (RULE-3) and
 * {@code OFFER_NOT_FOUND} element 12's (RULE-3); all four leave as {@link ShoppingException} and are rendered once, by the
 * service's one advice. The provider's failures are not caught here: {@link ProviderUnreadable} surfaces as the framework's
 * {@code 500}, which is element 12's answer to the same failure on the page and in the basket.
 *
 * <p><strong>The three adapters and the two values are the whole of its collaborators</strong> — the two reads, the one
 * configuration read, the probe the date is quoted with and the rate table the sentence is priced from. Nothing is cached and
 * nothing is stateful: every answer is composed from the reads the one request made (element 09 §Contract).
 *
 * @see CatalogController
 * @see SearchController
 * @see OfferController
 */
@Service
@RequiredArgsConstructor
class BrowsingService {

    /** The country the estimate is read for: element 09's route is asked by country and PL is the one these pages sell in. */
    private static final String COUNTRY = "PL";

    private static final String QUERY = "q";

    private static final String SORT = "sort";

    /** The four parameters that are not facets: the query the search reads and the three of an answer's own paging. */
    private static final Set<String> NOT_A_FACET = Set.of(QUERY, "page", "page_size", SORT);

    private final ProviderOfferClient offers;

    private final ProviderResultSetClient pages;

    private final ProviderConfigurationClient configurations;

    private final EstimateProbe probe;

    private final DeliveryRates rates;

    /**
     * Element 10's listing: one category's page, as element 05 composes it. The facets are none — a listing narrows by nothing the
     * query states — and {@code sort} is read from the request's own words, so a key this slice does not know falls back to
     * {@code relevance} and says {@code listed_default_order} rather than failing (RULE-3).
     *
     * @param categoryId the category the route named
     * @param page       the page asked for, one or later
     * @param pageSize   the request's override of the configured size, absent when it states none
     * @param parameters the request's query parameters, read for {@code sort} only
     * @return the result set, counting and ordering as element 05 states
     */
    ResultSetView catalog(String categoryId, int page, Integer pageSize, Map<String, List<String>> parameters) {
        ResultSetQuery query = new ResultSetQuery(null, page, pageSize, first(parameters, SORT), List.of());
        return ResultSetView.of(ResultSetComposition.defaultComposition()
                .compose(query, pages.readCatalog(categoryId, page, query.sort())));
    }

    /**
     * Element 11's query: every parameter that is not the query, the page, the page size or the order is one facet selection, sent
     * to the provider in the request's own spelling and echoed in {@code applied[]} so the chips row and the {@code NO_RESULTS}
     * refusal read it from the answer (RULE-1). A parameter stated with no value selects nothing and is not echoed.
     *
     * <p>A query with no text is {@code 422 QUERY_REQUIRED}, never widened to "everything" (RULE-3).
     *
     * @param page       the page asked for, one or later
     * @param pageSize   the request's override of the configured size, absent when it states none
     * @param parameters the request's query parameters, read for the query, the order and the facets
     * @return the result set, element 05's own shape
     */
    ResultSetView search(int page, Integer pageSize, Map<String, List<String>> parameters) {
        Map<String, String> facets = facetsOf(parameters);
        ResultSetQuery query = new ResultSetQuery(queryTextOf(parameters), page, pageSize, first(parameters, SORT),
                appliedOf(facets));
        return ResultSetView.of(ResultSetComposition.defaultComposition()
                .compose(query, pages.readSearch(query.query(), page, query.sort(), facets)));
    }

    /**
     * Element 12's page: element 04's object and element 06's sentence in one answer, so a request paints the whole page and no
     * second route supplies the date (RULE-1).
     *
     * @param offerNumber the offer the route named
     * @param confirmAt   the request's {@code confirm_at} probe, absent when it names none
     * @return the page, its date present or its reason stated inside it
     */
    OfferView offer(String offerNumber, String confirmAt) {
        OfferContent content = offers.read(offerNumber)
                .orElseThrow(() -> new ShoppingException(ShoppingException.Error.OFFER_NOT_FOUND, offerNumber));
        return OfferView.of(content, configurations.read(COUNTRY).orElse(null), probe, confirmAt, rates);
    }

    /** The first value a request states for one parameter, or {@code null} when it states none. */
    private static String first(Map<String, List<String>> parameters, String name) {
        List<String> values = parameters.get(name);
        return values == null || values.isEmpty() ? null : values.getFirst();
    }

    /** RULE-3: nothing to search for is refused, because an absent query widened to everything answers a question nobody asked. */
    private static String queryTextOf(Map<String, List<String>> parameters) {
        String text = first(parameters, QUERY);
        if (text == null || text.isBlank()) {
            throw new ShoppingException(ShoppingException.Error.QUERY_REQUIRED);
        }
        return text;
    }

    /** The selected facets, in the request's order, as the provider is asked for them (RULE-1). */
    private static Map<String, String> facetsOf(Map<String, List<String>> parameters) {
        Map<String, String> facets = new LinkedHashMap<>();
        parameters.forEach((name, values) -> {
            if (!NOT_A_FACET.contains(name) && !values.isEmpty() && !values.getFirst().isBlank()) {
                facets.put(name, values.getFirst());
            }
        });
        return facets;
    }

    private static List<AppliedFacet> appliedOf(Map<String, String> facets) {
        return facets.entrySet().stream()
                .map(facet -> new AppliedFacet(groupOf(facet.getKey()), facet.getValue()))
                .toList();
    }

    /**
     * {@code stan} names the group {@code Stan}: one case rule, stated once, so the echo is the group's own spelling.
     *
     * <p>It is a spelling rule and not a lookup in the answer's {@code facets[]}, because the {@code NO_RESULTS} step carries no
     * facet list to look the group up in and the two steps must echo the same word. A group whose wire name is not its parameter
     * name capitalised — a hyphenated one, say — would need the provider's taxonomy, which no golden of element 11 states.
     */
    private static String groupOf(String parameter) {
        return parameter.isEmpty() ? parameter
                : Character.toUpperCase(parameter.charAt(0)) + parameter.substring(1);
    }
}
