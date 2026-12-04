package shop.shopping.browsing;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

/**
 * {@code GET /offers/{offerNumber}} — element 03's page: element 04's object and element 06's sentence in one answer
 * (element 12).
 *
 * <p><strong>One request paints the whole page</strong>, and {@link BrowsingService#offer} paints it: the offer, the configuration
 * the date is walked with and the {@link OfferView} carrying both, so a second route for the date is the defect RULE-1 names. The
 * body carries {@code eta} whether or not there is a day, and an un-arrivable date travels inside it as {@code line_shown: false}
 * with its reason (RULE-2, D15, D20).
 *
 * <p><strong>An offer nobody sells is the only HTTP absence.</strong> The provider's {@code 404 OFFER_NOT_FOUND} becomes
 * {@code 404 OFFER_NOT_FOUND} with the number that was asked for (RULE-3), rendered by the service's one advice; an offer that
 * exists and cannot be shipped is still a page. Authority is {@code SCOPE_customer}, demanded by {@code AppConfiguration}'s matrix
 * before this handler runs (RULE-4).
 *
 * <p><strong>{@code confirm_at} is a probe</strong> (RULE-4): it reaches the calculation only while
 * {@code browsing.estimate.confirm-at-probe} is {@code true}, which {@link EstimateProbe} decides and this route never re-reads.
 */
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
