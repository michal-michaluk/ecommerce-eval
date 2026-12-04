package shop.shopping.browsing;

import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

/**
 * {@code GET /search?q=&<facet>=} — element 02's query answer, the same {@link ResultSet} body element 10 answers (element 11).
 *
 * <p><strong>A facet is a query parameter named after its group</strong> (RULE-1), and {@link BrowsingService#search} reads it as
 * one: the selection travels to the provider in the request's own spelling and is echoed in {@code applied[]}, while the counts
 * beside it are the provider's and are never recomputed here (RULE-4).
 *
 * <p><strong>Two refusals are the route's own</strong> and both are the service's to raise: a query with no text is
 * {@code 422 QUERY_REQUIRED}, never widened to "everything" (RULE-3), and a combination the provider answered with nothing is
 * {@code 404 NO_RESULTS} carrying the applied facets (RULE-2) — rendered by the service's one advice. {@code page} and
 * {@code page_size} are bound as numbers with a lower bound of one, so a malformed one is the framework's {@code 400}.
 */
@RestController
@RequiredArgsConstructor
class SearchController {

    private final BrowsingService browsing;

    @GetMapping(path = "/search", produces = APPLICATION_JSON_VALUE)
    ResultSetView search(@RequestParam(name = "page", defaultValue = "1") @Min(1) int page,
            @RequestParam(name = "page_size", required = false) @Min(1) Integer pageSize,
            @RequestParam MultiValueMap<String, String> parameters) {
        return browsing.search(page, pageSize, parameters);
    }
}
