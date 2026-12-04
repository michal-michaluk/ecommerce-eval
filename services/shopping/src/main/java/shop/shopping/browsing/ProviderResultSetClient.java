package shop.shopping.browsing;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.stereotype.Component;

import shop.shopping.money.Money;
import shop.shopping.offer.ItemAvailability;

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

    ListedPage readCatalog(String categoryId, Integer page, String sort) {
        Map<String, String> parameters = new LinkedHashMap<>();
        stated(parameters, PAGE, page);
        stated(parameters, SORT, sort);
        return pageOf(CATALOG + ProviderHttpClient.encoded(asked(categoryId, "category")), parameters);
    }

    ListedPage readSearch(String query, Integer page, String sort, Map<String, String> facets) {
        Map<String, String> parameters = new LinkedHashMap<>();
        parameters.put(QUERY, asked(query, "query"));
        parameters.putAll(facets);
        stated(parameters, PAGE, page);
        stated(parameters, SORT, sort);
        return pageOf(SEARCH, parameters);
    }

    private ListedPage pageOf(String route, Map<String, String> parameters) {
        return pageOf(provider.mapped(provider.body(route + queryOf(parameters)), Answer.class));
    }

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

    private static ListedPage pageOf(Answer answer) {
        return new ListedPage(answer.query(), ProviderUnreadable.required(answer.total(), "total"),
                ProviderUnreadable.required(answer.page(), PAGE), answer.sort(),
                answer.facets() == null ? List.of() : answer.facets().stream().map(ProviderResultSetClient::facetOf).toList(),
                answer.items() == null ? List.of() : answer.items().stream().map(ProviderResultSetClient::offerOf).toList());
    }

    private static Facet facetOf(AnsweredFacet facet) {
        return new Facet(ProviderUnreadable.required(facet.group(), "facet group"),
                ProviderUnreadable.required(facet.value(), "facet value"),
                ProviderUnreadable.required(facet.count(), "facet count"));
    }

    private static ListedPage.Offer offerOf(AnsweredItem item) {
        return new ListedPage.Offer(ProviderUnreadable.required(item.offerNumber(), "item offer number"),
                ProviderUnreadable.required(item.title(), "item title"),
                ProviderHttpClient.amountOf(ProviderUnreadable.required(item.price(), "item price")),
                item.availability());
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
