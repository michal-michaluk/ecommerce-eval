package shop.shopping.browsing;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import shop.shopping.error.ShoppingException;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

/**
 * {@code GET /search?q=&<facet>=} — element 02's query answer, the same {@link ResultSet} body element 10 answers
 * (element 11).
 *
 * <p><strong>A facet is a query parameter named after its group</strong> (RULE-1): every parameter that is not the query, the page,
 * the page size or the order is one selection, sent to the provider in the request's own spelling and echoed in
 * {@code applied[]} so the chips row and the {@code NO_RESULTS} refusal read it from the answer. The URL spells a parameter in
 * lower case ({@code stan}) and a group is capitalised ({@code Stan}), so the echo restores the group's own spelling and the client
 * reconstructs nothing; the counts beside it are the provider's and are never recomputed here (RULE-4). A parameter stated with no
 * value selects nothing and is not echoed: an empty chip is no selection.
 *
 * <p><strong>Two refusals are the route's own.</strong> A query with no text is {@code 422 QUERY_REQUIRED}, never widened to
 * "everything" (RULE-3), and a combination the provider answered with nothing is {@code 404 NO_RESULTS} carrying the applied facets
 * — an error state under that URL, not an empty list (RULE-2) — both rendered by the service's one advice. {@code page} and
 * {@code page_size} are bound as numbers with a lower bound of one, so a malformed one is the framework's {@code 400}.
 */
@RestController
@RequiredArgsConstructor
class SearchController {

    private static final String QUERY = "q";

    private static final String SORT = "sort";

    /** The four parameters that are not facets: the query the route reads and the three of the answer's own paging. */
    private static final Set<String> NOT_A_FACET = Set.of(QUERY, "page", "page_size", SORT);

    private final ProviderResultSetClient pages;

    @GetMapping(path = "/search", produces = APPLICATION_JSON_VALUE)
    ResultSetView search(@RequestParam(name = "page", defaultValue = "1") @Min(1) int page,
            @RequestParam(name = "page_size", required = false) @Min(1) Integer pageSize,
            @RequestParam MultiValueMap<String, String> parameters) {
        Map<String, String> facets = facetsOf(parameters);
        ResultSetQuery query = new ResultSetQuery(queryTextOf(parameters), page, pageSize, parameters.getFirst(SORT),
                appliedOf(facets));
        return ResultSetView.of(ResultSetComposition.defaultComposition()
                .compose(query, pages.readSearch(query.query(), page, query.sort(), facets)));
    }

    /** RULE-3: nothing to search for is refused, because an absent query widened to everything answers a question nobody asked. */
    private static String queryTextOf(MultiValueMap<String, String> parameters) {
        String text = parameters.getFirst(QUERY);
        if (text == null || text.isBlank()) {
            throw new ShoppingException(ShoppingException.Error.QUERY_REQUIRED);
        }
        return text;
    }

    /** The selected facets, in the request's order, as the provider is asked for them (RULE-1). */
    private static Map<String, String> facetsOf(MultiValueMap<String, String> parameters) {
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
