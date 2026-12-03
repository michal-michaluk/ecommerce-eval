package shop.shopping.browsing;

import java.util.List;

import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

/**
 * {@code GET /catalog/{categoryId}} — element 01's listing, answered as element 05's {@link ResultSet} (element 10).
 *
 * <p><strong>It reads and composes, and decides nothing else.</strong> The provider states a page of facts and this route asks
 * element 05's composition for the answer; the two refusals element 10 states leave as {@link shop.shopping.error.ShoppingException}
 * and are rendered once, by the service's one advice ({@code PAGE_OUT_OF_RANGE}, {@code NO_RESULTS}). The authority is
 * {@code SCOPE_customer} and it is demanded by {@code AppConfiguration}'s matrix before this handler runs, so a caller without it is
 * answered {@code 401}/{@code 403} and no read happens (RULE-4).
 *
 * <p><strong>{@code page_size} is the deployment's, and a request may override it</strong> (RULE-5): absent, the answer states the
 * configured 60; named, the answer states the override and the page count derived from it. {@code sort} is read from the query
 * parameters and passed to element 05's composition in the request's own words, so a key this slice does not know falls back to
 * {@code relevance} and says {@code listed_default_order} rather than failing (RULE-3).
 *
 * <p><strong>The two numeric parameters are the framework's to validate.</strong> {@code page} and {@code page_size} are bound as
 * numbers with a lower bound of one, so a value that is no number and a page or size below the first are answered {@code 400} by
 * the framework — {@code http.framework-status} keeps that status where the envelope is described, and a handler that parsed them
 * itself turned the same input into an uncoded {@code 500}.
 */
@RestController
@RequiredArgsConstructor
class CatalogController {

    private static final String SORT = "sort";

    private final ProviderResultSetClient pages;

    @GetMapping(path = "/catalog/{categoryId}", produces = APPLICATION_JSON_VALUE)
    ResultSetView category(@PathVariable String categoryId,
            @RequestParam(name = "page", defaultValue = "1") @Min(1) int page,
            @RequestParam(name = "page_size", required = false) @Min(1) Integer pageSize,
            @RequestParam MultiValueMap<String, String> parameters) {
        ResultSetQuery query = new ResultSetQuery(null, page, pageSize, parameters.getFirst(SORT), List.of());
        return ResultSetView.of(ResultSetComposition.defaultComposition()
                .compose(query, pages.readCatalog(categoryId, page, query.sort())));
    }
}
