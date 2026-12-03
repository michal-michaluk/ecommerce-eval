package shop.shopping.browsing;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import shop.shopping.delivery.DeliveryRates;
import shop.shopping.error.ShoppingException;
import shop.shopping.offer.OfferContent;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

/**
 * {@code GET /offers/{offerNumber}} — element 03's page: element 04's object and element 06's sentence in one answer
 * (element 12).
 *
 * <p><strong>One request paints the whole page.</strong> Reading the offer and then a second route for its date is the defect
 * RULE-1 names, so this handler reads the offer, reads the configuration the date is walked with and answers both in one
 * {@link OfferView}: the body carries {@code eta} whether or not there is a day, and an un-arrivable date travels inside it as
 * {@code line_shown: false} with its reason (RULE-2, D15, D20).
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

    /**
     * The country the estimate is read for: element 09's configuration route is asked by country and PL is the one the deployment's
     * pages sell in (its own golden states it). One country is one configuration, and a page that answered for another would quote
     * another calendar's dates; a deployment holding several needs the key element 09 does not yet state.
     */
    private static final String COUNTRY = "PL";

    private final ProviderOfferClient offers;

    private final ProviderConfigurationClient configurations;

    private final EstimateProbe probe;

    private final DeliveryRates rates;

    @GetMapping(path = "/offers/{offerNumber}", produces = APPLICATION_JSON_VALUE)
    OfferView offer(@PathVariable String offerNumber,
            @RequestParam(name = "confirm_at", required = false) String confirmAt) {
        OfferContent content = offers.read(offerNumber)
                .orElseThrow(() -> new ShoppingException(ShoppingException.Error.OFFER_NOT_FOUND, offerNumber));
        return OfferView.of(content, configurations.read(COUNTRY).orElse(null), probe, confirmAt, rates);
    }
}
