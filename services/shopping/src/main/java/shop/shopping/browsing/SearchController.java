package shop.shopping.browsing;

import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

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
