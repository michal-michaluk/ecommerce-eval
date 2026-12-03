package shop.shopping.browsing;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.response.DefaultResponseCreator;
import org.springframework.web.client.RestClient;

import shop.shopping.money.Money;
import shop.shopping.offer.ItemAvailability;
import shop.shopping.offer.OfferBrand;
import shop.shopping.offer.OfferContent;
import shop.shopping.offer.OfferContentRead;
import shop.shopping.offer.OfferFulfilment;
import shop.shopping.offer.OfferIdentity;
import shop.shopping.offer.OfferPrice;
import shop.shopping.offer.OfferSeller;
import shop.shopping.offer.OfferStock;
import shop.shopping.offer.OfferUnreadable;
import shop.shopping.offer.OfferVariants;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

/**
 * Element 09's first route as element 04's object: the two goldens that answer an offer, the refusal that answers nothing, and the
 * fault profiles the shared read keeps for the basket's and the checkout's red runs.
 *
 * <p>The bodies are the prove document's own, copied whole, so a field the goldens stop stating fails here instead of at the page:
 * that is what the strict mapper buys (element 09 RULE-5).
 */
class ProviderOfferReadTest {

    private static final String OFFER = "17215270927";

    /** Element 09 step 1: an offer answered whole, with its variant block, its stock count and its seller. */
    private static final String WHOLE_OFFER = """
            {
              "identity": {
                "offer_number": "17215270927",
                "title": "UGREEN Hub Adapter Stacja Revodok USB-C Do 3xUSB USB-C HDMI 4K 30Hz PD 100W",
                "brand": { "name": "UGREEN", "verified": false },
                "condition": "new",
                "breadcrumb": ["Allegro", "Elektronika", "Komputery", "Urządzenia sieciowe", "Huby USB"]
              },
              "variants": {
                "attributes": ["Kolor/Wzór", "Liczba portów"],
                "selected": ["Kolor/Wzór#1", "Liczba portów#5"],
                "offered": 14
              },
              "price": { "current": "85,67", "prior": null, "badge": "SMART" },
              "availability": "available",
              "stock": { "units": 9 },
              "seller": { "name": "Oficjalny sklep UGREEN", "account_type": "company", "recommends": "99,5" },
              "fulfilment": { "warehouse": "WAW-1", "custom_order": false }
            }""";

    /** Element 09 step 2: an out-of-stock offer answered rather than refused, with no variant block and no brand. */
    private static final String OUT_OF_STOCK_OFFER = """
            {
              "identity": { "offer_number": "OUT-0001", "title": "seeded out-of-stock offer" },
              "price": { "current": "19,99", "prior": null, "badge": null },
              "availability": "outOfStock",
              "stock": { "units": 0 },
              "seller": { "name": "seeded seller", "account_type": "company", "recommends": null },
              "fulfilment": { "warehouse": "WAW-1", "custom_order": false }
            }""";

    /** Element 09 step 3: an unknown offer refused in the provider's own envelope — {@code code}, never this service's {@code error}. */
    private static final String OFFER_NOT_FOUND = """
            { "code": "OFFER_NOT_FOUND", "offer_number": "does-not-exist" }""";

    private final RestClient.Builder builder = RestClient.builder();

    private final MockRestServiceServer provider = MockRestServiceServer.bindTo(builder).build();

    @Test
    void mapsTheOfferTheProviderAnswersWhole() {
        expect("/offers/" + OFFER, answered(200, WHOLE_OFFER));

        assertThat(read(ProviderFault.none).read(OFFER)).contains(ProviderOfferContentFixture.theWholeOffer());
        provider.verify();
    }

    @Test
    void carriesTheStockCountBesideTheStateThePageShows() {
        expect("/offers/" + OFFER, answered(200, WHOLE_OFFER));

        OfferContent offer = read(ProviderFault.none).read(OFFER).orElseThrow();

        assertThat(offer.stock().someLeft()).isTrue();
        assertThat(offer.availability().allowsHandOff()).isTrue();
    }

    @Test
    void mapsTheCatalogueProductNumberTheProviderStates() {
        expect("/offers/" + OFFER, answered(200, WHOLE_OFFER.replace("\"offer_number\": \"17215270927\",",
                "\"offer_number\": \"17215270927\", \"product_number\": \"75423\",")));

        assertThat(read(ProviderFault.none).read(OFFER).orElseThrow().identity().productNumber()).isEqualTo("75423");
    }

    @Test
    void leavesTheProductNumberAbsentWhenTheProviderStatesNone() {
        expect("/offers/" + OFFER, answered(200, WHOLE_OFFER));

        assertThat(read(ProviderFault.none).read(OFFER).orElseThrow().identity().productNumber()).isNull();
    }

    @Test
    void answersASingleVariantOfferWhenTheProviderSendsNoVariantBlock() {
        expect("/offers/OUT-0001", answered(200, OUT_OF_STOCK_OFFER));

        assertThat(read(ProviderFault.none).read("OUT-0001"))
                .contains(ProviderOfferContentFixture.theOutOfStockOffer());
    }

    @Test
    void leavesTheSectionsNoGoldenStatesAbsentRatherThanInvented() {
        expect("/offers/" + OFFER, answered(200, WHOLE_OFFER));

        OfferContent offer = read(ProviderFault.none).read(OFFER).orElseThrow();

        assertThat(offer.media()).isEmpty();
        assertThat(offer.parameters()).isEmpty();
        assertThat(offer.ratings()).isNull();
        assertThat(offer.otherSellers()).isNull();
        assertThat(offer.returns()).isNull();
        assertThat(offer.boughtProduct()).isNull();
        assertThat(offer.boughtOffer()).isNull();
    }

    @Test
    void answersNoOfferWhenTheProviderRefusesTheOfferItDoesNotHold() {
        expect("/offers/does-not-exist", answered(404, OFFER_NOT_FOUND));

        assertThat(read(ProviderFault.none).read("does-not-exist")).isEmpty();
        provider.verify();
    }

    @Test
    void failsLoudlyOnAPropertyNoReadOfThisSliceModels() {
        expect("/offers/" + OFFER, answered(200, WHOLE_OFFER.replaceFirst("\\{",
                """
                        { "bought_product": 160,""")));

        assertThatThrownBy(() -> read(ProviderFault.none).read(OFFER))
                .isInstanceOf(OfferUnreadable.class)
                .hasMessageContaining("bought_product");
    }

    @Test
    void answersAReadFailedWhenTheOfferStatesNoAvailability() {
        expect("/offers/OUT-0001", answered(200, OUT_OF_STOCK_OFFER.replace("\"availability\": \"outOfStock\",", "")));

        assertThatThrownBy(() -> read(ProviderFault.none).read("OUT-0001"))
                .isInstanceOf(OfferUnreadable.class)
                .hasMessageContaining("availability");
    }

    @Test
    void statesAPriorPriceOnlyWhenItIsAReduction() {
        expect("/offers/" + OFFER, answered(200, WHOLE_OFFER.replace("\"prior\": null", "\"prior\": \"99,00\"")));
        expect("/offers/" + OFFER, answered(200, WHOLE_OFFER.replace("\"prior\": null", "\"prior\": \"85,00\"")));
        OfferContentRead read = read(ProviderFault.none);

        assertThat(read.read(OFFER).orElseThrow().price().prior()).isEqualTo(new Money(99000, "PLN"));
        assertThat(read.read(OFFER).orElseThrow().price().prior()).isNull();
    }

    @Test
    void answersTheMovedPriceWhenTheFaultMovesIt() {
        expect("/offers/" + OFFER, answered(200, WHOLE_OFFER));

        Money moved = read(ProviderFault.priceChanged).read(OFFER).orElseThrow().price().current();

        assertThat(moved).isEqualTo(ProviderHttpClient.amountOf(ProviderOfferClient.MOVED_PRICE));
        assertThat(moved.amount()).isNotEqualTo(85670);
    }

    @Test
    void answersAReadFailedWhenTheFaultRefusesTheCall() {
        assertThatThrownBy(() -> read(ProviderFault.unreadable).read(OFFER))
                .isInstanceOfSatisfying(OfferUnreadable.class, failed -> {
                    assertThat(failed.reason()).isEqualTo(OfferUnreadable.Reason.refused);
                    assertThat(failed).hasMessageContaining("refuses the call");
                });
        provider.verify();
    }

    @Test
    void answersAReadFailedWhenTheFaultNeverAnswers() {
        assertThatThrownBy(() -> read(ProviderFault.unavailable).read(OFFER))
                .isInstanceOfSatisfying(OfferUnreadable.class, failed -> {
                    assertThat(failed.reason()).isEqualTo(OfferUnreadable.Reason.unanswered);
                    assertThat(failed).hasMessageContaining("never answers");
                });
        provider.verify();
    }

    @Test
    void tellsARefusedAnswerFromAnAnswerThatNeverCame() {
        expect("/offers/" + OFFER, answered(200, WHOLE_OFFER.replace("\"title\"",
                "\"seeded\": true, \"title\"")));

        assertThatThrownBy(() -> read(ProviderFault.none).read(OFFER))
                .isInstanceOfSatisfying(OfferUnreadable.class, failed -> {
                    assertThat(failed.reason()).isEqualTo(OfferUnreadable.Reason.refused);
                    assertThat(failed).hasMessageContaining("seeded");
                });
    }

    @Test
    void answersAReadFailedWhenTheAmountIsNoMoneyText() {
        expect("/offers/" + OFFER, answered(200, WHOLE_OFFER.replace("\"current\": \"85,67\"",
                "\"current\": \"osiemdziesiąt\"")));

        assertThatThrownBy(() -> read(ProviderFault.none).read(OFFER))
                .isInstanceOfSatisfying(OfferUnreadable.class,
                        failed -> assertThat(failed).hasMessageContaining("osiemdziesiąt"));
    }

    @Test
    void answersAReadFailedWhenTheBodyIsNoJSON() {
        expect("/offers/" + OFFER, answered(200, "not a body at all"));

        assertThatThrownBy(() -> read(ProviderFault.none).read(OFFER))
                .isInstanceOf(OfferUnreadable.class)
                .hasMessageContaining("does not model");
    }

    @Test
    void answersAReadFailedWhenTheProviderAnswersAnError() {
        expect("/offers/" + OFFER, answered(500, """
                { "message": "seeded failure" }"""));

        assertThatThrownBy(() -> read(ProviderFault.none).read(OFFER))
                .isInstanceOf(OfferUnreadable.class)
                .hasMessageContaining("500");
    }

    @Test
    void answersAReadFailedWhenTheProviderRefusesWithAnotherCode() {
        expect("/offers/" + OFFER, answered(404, """
                { "code": "NO_CONFIGURATION", "country": "PL" }"""));

        assertThatThrownBy(() -> read(ProviderFault.none).read(OFFER))
                .isInstanceOf(OfferUnreadable.class)
                .hasMessageContaining("404");
    }

    @Test
    void refusesAReadThatNamesNoOffer() {
        assertThatThrownBy(() -> read(ProviderFault.none).read(" "))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("no offer");
        assertThatThrownBy(() -> read(ProviderFault.none).read(null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("no offer");
    }

    private void expect(String route, DefaultResponseCreator answer) {
        provider.expect(requestTo(ProviderFixture.BASE_URL + route)).andRespond(answer);
    }

    private OfferContentRead read(ProviderFault fault) {
        return ProviderFixture.offerRead(builder.build(), fault);
    }

    private static DefaultResponseCreator answered(int status, String body) {
        return withStatus(HttpStatusCode.valueOf(status)).contentType(MediaType.APPLICATION_JSON).body(body);
    }

    /** Element 04's object as the two offer goldens state it — one whole offer and one with no variant block. */
    public static final class ProviderOfferContentFixture {

        private ProviderOfferContentFixture() {
        }

        static OfferContent theWholeOffer() {
            return new OfferContent(
                    new OfferIdentity(OFFER, null, "UGREEN Hub Adapter Stacja Revodok USB-C Do 3xUSB USB-C HDMI 4K 30Hz PD 100W",
                            new OfferBrand("UGREEN", false), OfferIdentity.Condition.newCondition,
                            List.of("Allegro", "Elektronika", "Komputery", "Urządzenia sieciowe", "Huby USB")),
                    new OfferVariants(List.of("Kolor/Wzór", "Liczba portów"),
                            List.of("Kolor/Wzór#1", "Liczba portów#5"), 14),
                    new OfferPrice(new Money(85670, "PLN"), null, "SMART"), ItemAvailability.available,
                    new OfferStock(9), new OfferSeller("Oficjalny sklep UGREEN", OfferSeller.AccountType.company, "99,5"),
                    new OfferFulfilment("WAW-1", false), List.of(), List.of(), null, null, null, null, null);
        }

        static OfferContent theOutOfStockOffer() {
            return new OfferContent(
                    new OfferIdentity("OUT-0001", null, "seeded out-of-stock offer", null, null, List.of()),
                    OfferVariants.singleVariant(),
                    new OfferPrice(new Money(19990, "PLN"), null, null), ItemAvailability.outOfStock,
                    new OfferStock(0), new OfferSeller("seeded seller", OfferSeller.AccountType.company, null),
                    new OfferFulfilment("WAW-1", false), List.of(), List.of(), null, null, null, null, null);
        }
    }
}
