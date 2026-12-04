package shop.shopping.browsing;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

@RestController
@RequiredArgsConstructor
class OfferController {

    private final BrowsingService browsing;

    @GetMapping(path = "/offers/{offerNumber}", produces = APPLICATION_JSON_VALUE)
    OfferView offer(@PathVariable String offerNumber,
            @RequestParam(name = "confirm_at", required = false) String confirmAt) {
        return browsing.offer(offerNumber, confirmAt);
    }
}
