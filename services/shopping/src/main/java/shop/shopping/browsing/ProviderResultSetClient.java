package shop.shopping.browsing;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.stereotype.Component;

import shop.shopping.money.Money;
import shop.shopping.offer.ItemAvailability;

/**
 * The two result-set routes of element 09 — {@code GET /catalog/{categoryId}?page=&sort=} and {@code GET /search?q=&<facet>=} — read
 * as the provider's page of facts and nothing more (element 05, RULE-6).
 *
 * <p><strong>The request is the contract's own shape.</strong> The provider answers a search by the parameter set it is asked with,
 * so this adapter sends exactly what the caller states: {@code q} and the applied facets, and {@code page}/{@code sort} only when
 * they are stated. A page number invented here would ask a question the golden never asked and be answered with an empty set —
 * {@code total: 0} for a query that has results — which is the silent wrong answer this slice exists to avoid.
 *
 * <p><strong>No paging arithmetic, no ordering rule, no state.</strong> The provider states a set: what was asked ({@code query}),
 * how many it counts ({@code total}), which page it answered ({@code page}), how it sorted it ({@code sort}), the facet counts and
 * the items. {@code page_size}, {@code pages}, the four {@code state} values and the fallback of an unknown sort key are element
 * 05's and are derived there on every answer (element 05 RULE-1, RULE-5). A refusal element 05 states is never clamped here.
 *
 * <p><strong>A set with nothing in it is an answer, not a refusal</strong> (element 09, step 8): {@code total: 0} with
 * {@code facets: []} and {@code items: []} is the provider stating that the query matched nothing, and element 05 turns that into
 * {@code error_no_results}. Neither route's contract names a {@code 404}, so no answer of these two is an absence here.
 *
 * <p><strong>Only what the goldens state is mapped.</strong> An item carries its offer number, its title, its amount and its
 * availability — the four keys goldens 6–8 send — and each facet its group, value and count. Element 05's {@code photo},
 * {@code ratings}, {@code position} and {@code other_options} are not mapped, for the same reason element 04's {@code media} and
 * {@code parameters} are not: no golden states a value of any of them, so their wire shape would be invented here (RULE-5, and
 * {@code ProviderOfferClient} says the same for the offer's sections).
 *
 * <p>{@link ProviderFault#priceChanged} moves an <em>offer</em> read and nothing here: a listing's amount is a display fact no
 * reprice compares, so the fault that exists for checkout's {@code 422 PRICE_CHANGED} leaves a page's prices alone.
 */
@Component
final class ProviderResultSetClient {

    private static final String CATALOG = "/catalog/";

    private static final String SEARCH = "/search";

    private static final String PAGE = "page";

    private static final String SORT = "sort";

    private static final String QUERY = "q";

    private final ProviderHttpClient provider;

    ProviderResultSetClient(ProviderHttpClient provider) {
        this.provider = provider;
    }

    /**
     * Reads one category's page.
     *
     * @param categoryId the category the listing renders, its own path segment
     * @param page       the page asked for, sent only when the caller states one
     * @param sort       the sort key the request states, sent as stated even when it is not one this slice knows
     * @return the page the provider answered
     */
    Page readCatalog(String categoryId, Integer page, String sort) {
        Map<String, String> parameters = new LinkedHashMap<>();
        stated(parameters, PAGE, page);
        stated(parameters, SORT, sort);
        return pageOf(CATALOG + ProviderHttpClient.encoded(asked(categoryId, "category")), parameters);
    }

    /**
     * Reads one query's page, with the facets the request applied.
     *
     * @param query  the query text, echoed back by the provider
     * @param page   the page asked for, sent only when the caller states one
     * @param sort   the sort key the request states, sent only when the caller states one
     * @param facets the facet selections the query applies, in the request's order
     * @return the page the provider answered
     */
    Page readSearch(String query, Integer page, String sort, Map<String, String> facets) {
        Map<String, String> parameters = new LinkedHashMap<>();
        parameters.put(QUERY, asked(query, "query"));
        parameters.putAll(facets);
        stated(parameters, PAGE, page);
        stated(parameters, SORT, sort);
        return pageOf(SEARCH, parameters);
    }

    private Page pageOf(String route, Map<String, String> parameters) {
        return pageOf(provider.mapped(provider.body(route + queryOf(parameters)), Answer.class));
    }

    /** A request component the caller states: asking for no category or no query is a caller's defect, never a provider's answer. */
    private static String asked(String stated, String what) {
        if (stated == null || stated.isBlank()) {
            throw new IllegalArgumentException("a page read names no " + what);
        }
        return stated.strip();
    }

    private static void stated(Map<String, String> parameters, String name, Object value) {
        if (value != null) {
            parameters.put(name, value.toString());
        }
    }

    private static String queryOf(Map<String, String> parameters) {
        StringBuilder query = new StringBuilder();
        parameters.forEach((name, value) -> query.append(query.isEmpty() ? "?" : "&")
                .append(ProviderHttpClient.encoded(name)).append('=')
                .append(ProviderHttpClient.encoded(value)));
        return query.toString();
    }

    private static Page pageOf(Answer answer) {
        return new Page(answer.query(), ProviderUnreadable.required(answer.total(), "total"),
                ProviderUnreadable.required(answer.page(), PAGE), answer.sort(),
                answer.facets() == null ? List.of() : answer.facets().stream().map(ProviderResultSetClient::facetOf).toList(),
                answer.items() == null ? List.of() : answer.items().stream().map(ProviderResultSetClient::itemOf).toList());
    }

    private static Facet facetOf(AnsweredFacet facet) {
        return new Facet(ProviderUnreadable.required(facet.group(), "facet group"),
                ProviderUnreadable.required(facet.value(), "facet value"),
                ProviderUnreadable.required(facet.count(), "facet count"));
    }

    private static Item itemOf(AnsweredItem item) {
        return new Item(ProviderUnreadable.required(item.offerNumber(), "item offer number"),
                ProviderUnreadable.required(item.title(), "item title"),
                ProviderHttpClient.amountOf(ProviderUnreadable.required(item.price(), "item price")),
                item.availability());
    }

    /**
     * One page as the provider stated it — the facts element 05 derives its answer from, and no part of that answer.
     *
     * @param query  the query the provider echoed; absent for a category listing
     * @param total  how many offers the set holds, the provider's own count
     * @param page   the page the provider answered
     * @param sort   the sort the provider applied, as it names it
     * @param facets the facet counts of the set, each the provider's own number
     * @param items  the offers on this page, in the provider's order
     */
    record Page(String query, int total, int page, String sort, List<Facet> facets, List<Item> items) {
    }

    /**
     * One facet count of the set.
     *
     * @param group the facet's group, as the provider names it
     * @param value the value within that group
     * @param count how many offers that value narrows the set to
     */
    record Facet(String group, String value, int count) {
    }

    /**
     * One offer on a page: what a result row renders, before element 05 gives it a position and one row per product.
     *
     * @param offerNumber  the identity the offer page is read by
     * @param title        the concise title the row shows
     * @param price        the amount as element 04 carries it
     * @param availability whether the hand-off is offered, absent when the provider states no state for a row
     */
    record Item(String offerNumber, String title, Money price, ItemAvailability availability) {
    }

    private record Answer(String query, Integer total, Integer page, String sort, List<AnsweredFacet> facets,
            List<AnsweredItem> items) {
    }

    private record AnsweredFacet(String group, String value, Integer count) {
    }

    private record AnsweredItem(@JsonProperty("offer_number") String offerNumber, String title, String price,
            ItemAvailability availability) {
    }
}
