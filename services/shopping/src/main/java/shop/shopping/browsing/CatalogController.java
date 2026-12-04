package shop.shopping.browsing;

import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

@RestController
@RequiredArgsConstructor
class CatalogController {

    private final BrowsingService browsing;

    @GetMapping(path = "/catalog/{categoryId}", produces = APPLICATION_JSON_VALUE)
    ResultSetView category(@PathVariable String categoryId,
            @RequestParam(name = "page", defaultValue = "1") @Min(1) int page,
            @RequestParam(name = "page_size", required = false) @Min(1) Integer pageSize,
            @RequestParam MultiValueMap<String, String> parameters) {
        return browsing.catalog(categoryId, page, pageSize, parameters);
    }
}
