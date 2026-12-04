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

@Service
@RequiredArgsConstructor
class BrowsingService {

    private static final String COUNTRY = "PL";

    private static final String QUERY = "q";

    private static final String SORT = "sort";

    private static final Set<String> NOT_A_FACET = Set.of(QUERY, "page", "page_size", SORT);

    private final ProviderOfferClient offers;

    private final ProviderResultSetClient pages;

    private final ProviderConfigurationClient configurations;

    private final EstimateProbe probe;

    private final DeliveryRates rates;

    ResultSetView catalog(String categoryId, int page, Integer pageSize, Map<String, List<String>> parameters) {
        ResultSetQuery query = new ResultSetQuery(null, page, pageSize, first(parameters, SORT), List.of());
        return ResultSetView.of(ResultSetComposition.defaultComposition()
                .compose(query, pages.readCatalog(categoryId, page, query.sort())));
    }

    ResultSetView search(int page, Integer pageSize, Map<String, List<String>> parameters) {
        Map<String, String> facets = facetsOf(parameters);
        ResultSetQuery query = new ResultSetQuery(queryTextOf(parameters), page, pageSize, first(parameters, SORT),
                appliedOf(facets));
        return ResultSetView.of(ResultSetComposition.defaultComposition()
                .compose(query, pages.readSearch(query.query(), page, query.sort(), facets)));
    }

    OfferView offer(String offerNumber, String confirmAt) {
        OfferContent content = offers.read(offerNumber)
                .orElseThrow(() -> new ShoppingException(ShoppingException.Error.OFFER_NOT_FOUND, offerNumber));
        return OfferView.of(content, configurations.read(COUNTRY).orElse(null), probe, confirmAt, rates);
    }

    private static String first(Map<String, List<String>> parameters, String name) {
        List<String> values = parameters.get(name);
        return values == null || values.isEmpty() ? null : values.getFirst();
    }

    private static String queryTextOf(Map<String, List<String>> parameters) {
        String text = first(parameters, QUERY);
        if (text == null || text.isBlank()) {
            throw new ShoppingException(ShoppingException.Error.QUERY_REQUIRED);
        }
        return text;
    }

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

    private static String groupOf(String parameter) {
        return parameter.isEmpty() ? parameter
                : Character.toUpperCase(parameter.charAt(0)) + parameter.substring(1);
    }
}
