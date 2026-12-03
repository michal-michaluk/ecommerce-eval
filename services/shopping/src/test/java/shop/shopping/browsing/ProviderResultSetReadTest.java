package shop.shopping.browsing;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.response.DefaultResponseCreator;
import org.springframework.web.client.RestClient;

import shop.shopping.money.Money;
import shop.shopping.offer.ItemAvailability;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

/**
 * Element 09's two result-set routes as the facts element 05 derives its answer from: a category page, a query page that echoes the
 * query, and a query that matched nothing — which is an answer, not a refusal.
 *
 * <p>The requested URIs are the goldens' own, because the shipped provider matches a search on the whole parameter set it is asked
 * with: a {@code page} or a {@code sort} this adapter invented would miss the seeded answer and come back {@code total: 0}.
 */
class ProviderResultSetReadTest {

    /** Element 09 step 6: a category answered as a set the listing renders. */
    private static final String CATALOG_PAGE = """
            {
              "query": null,
              "total": 2000,
              "page": 1,
              "sort": "relevance",
              "facets": [
                { "group": "Stan", "value": "nowe", "count": 1916 },
                { "group": "Stan", "value": "odnowione", "count": 84 }
              ],
              "items": [
                { "offer_number": "17215270927", "title": "UGREEN Hub Adapter Stacja Revodok USB-C", "price": "85,67", "availability": "available" },
                { "offer_number": "15817326864", "title": "UGREEN Nexode Air 65W szara", "price": "97,93", "availability": "available" }
              ]
            }""";

    /** Element 09 step 7: a query answered as a set, with the query echoed. */
    private static final String SEARCH_PAGE = """
            {
              "query": "iPhone charger",
              "total": 1916,
              "page": 1,
              "sort": "relevance",
              "facets": [
                { "group": "Stan", "value": "nowe", "count": 1916 },
                { "group": "Stan", "value": "odnowione", "count": 84 }
              ],
              "items": [
                { "offer_number": "17215270927", "title": "UGREEN Hub Adapter Stacja Revodok USB-C", "price": "85,67", "availability": "available" }
              ]
            }""";

    /** Element 09 step 8: a query with no result is an answer, not a refusal. */
    private static final String EMPTY_SEARCH_PAGE = """
            {
              "query": "iPhone charger",
              "total": 0,
              "page": 1,
              "sort": "relevance",
              "facets": [],
              "items": []
            }""";

    private final RestClient.Builder builder = RestClient.builder();

    private final MockRestServiceServer provider = MockRestServiceServer.bindTo(builder).build();

    @Test
    void mapsTheCategoryPageTheProviderAnswers() {
        expect("/catalog/elektronika?page=1&sort=relevance", answered(200, CATALOG_PAGE));

        assertThat(read(ProviderFault.none).readCatalog("elektronika", 1, "relevance"))
                .isEqualTo(ProviderResultSetFixture.theCategoryPage());
        provider.verify();
    }

    @Test
    void echoesTheQueryAndTheFacetsTheRequestApplied() {
        expect("/search?q=iPhone+charger&stan=nowe", answered(200, SEARCH_PAGE));

        ProviderResultSetClient.Page page = read(ProviderFault.none)
                .readSearch("iPhone charger", null, null, Map.of("stan", "nowe"));

        assertThat(page.query()).isEqualTo("iPhone charger");
        assertThat(page.total()).isEqualTo(1916);
        assertThat(page.items()).hasSize(1);
        provider.verify();
    }

    @Test
    void asksForNoPageTheCallerDidNotState() {
        expect("/catalog/elektronika", answered(200, CATALOG_PAGE));

        assertThat(read(ProviderFault.none).readCatalog("elektronika", null, null).total()).isEqualTo(2000);
        provider.verify();
    }

    @Test
    void sendsThePageAndTheSortOnlyWhenTheCallerStatesThem() {
        expect("/search?q=iPhone+charger&stan=nowe&page=2&sort=price_asc",
                answered(200, SEARCH_PAGE.replace("\"page\": 1", "\"page\": 2")));

        assertThat(read(ProviderFault.none)
                .readSearch("iPhone charger", 2, "price_asc", Map.of("stan", "nowe")).page()).isEqualTo(2);
        provider.verify();
    }

    @Test
    void statesASearchThatMatchedNothingAsAnAnswerAndNotAsAFailure() {
        expect("/search?q=iPhone+charger&stan=odnowione", answered(200, EMPTY_SEARCH_PAGE));

        ProviderResultSetClient.Page page = read(ProviderFault.none)
                .readSearch("iPhone charger", null, null, Map.of("stan", "odnowione"));

        assertThat(page.total()).isZero();
        assertThat(page.facets()).isEmpty();
        assertThat(page.items()).isEmpty();
    }

    @Test
    void asksForThePageItIsToldToAskForAndStatesTheCountTheProviderAnswers() {
        expect("/catalog/elektronika?page=7&sort=relevance",
                answered(200, CATALOG_PAGE.replace("\"page\": 1", "\"page\": 7")));

        ProviderResultSetClient.Page page = read(ProviderFault.none).readCatalog("elektronika", 7, "relevance");

        assertThat(page.page()).isEqualTo(7);
        assertThat(page.total()).isEqualTo(2000);
        provider.verify();
    }

    @Test
    void sendsTheSortTheRequestStatesEvenWhenItIsNoKeyThisSliceKnows() {
        expect("/catalog/elektronika?page=1&sort=most-liked",
                answered(200, CATALOG_PAGE.replace("\"sort\": \"relevance\"", "\"sort\": \"most-liked\"")));

        assertThat(read(ProviderFault.none).readCatalog("elektronika", 1, "most-liked").sort()).isEqualTo("most-liked");
    }

    @Test
    void failsLoudlyOnAPropertyNoReadOfThisSliceModels() {
        expect("/catalog/elektronika?page=1&sort=relevance", answered(200, CATALOG_PAGE.replaceFirst("\"total\"",
                "\"seeded_at\": \"2026-11-26\", \"total\"")));

        assertThatThrownBy(() -> read(ProviderFault.none).readCatalog("elektronika", 1, "relevance"))
                .isInstanceOf(ProviderUnreadable.class)
                .hasMessageContaining("seeded_at");
    }

    @Test
    void failsLoudlyOnAnItemPropertyNoReadOfThisSliceModels() {
        expect("/catalog/elektronika?page=1&sort=relevance", answered(200, CATALOG_PAGE.replace("\"title\": \"UGREEN Hub",
                "\"rating\": \"4,87\", \"title\": \"UGREEN Hub")));

        assertThatThrownBy(() -> read(ProviderFault.none).readCatalog("elektronika", 1, "relevance"))
                .isInstanceOf(ProviderUnreadable.class)
                .hasMessageContaining("rating");
    }

    @Test
    void answersAReadFailedWhenThePageStatesNoTotal() {
        expect("/catalog/elektronika?page=1&sort=relevance", answered(200,
                CATALOG_PAGE.replace("\"total\": 2000,", "")));

        assertThatThrownBy(() -> read(ProviderFault.none).readCatalog("elektronika", 1, "relevance"))
                .isInstanceOf(ProviderUnreadable.class)
                .hasMessageContaining("total");
    }

    @Test
    void answersAReadFailedWhenAFacetStatesNoCount() {
        expect("/catalog/elektronika?page=1&sort=relevance", answered(200,
                CATALOG_PAGE.replace("\"value\": \"nowe\", \"count\": 1916", "\"value\": \"nowe\"")));

        assertThatThrownBy(() -> read(ProviderFault.none).readCatalog("elektronika", 1, "relevance"))
                .isInstanceOf(ProviderUnreadable.class)
                .hasMessageContaining("facet count");
    }

    @Test
    void answersAReadFailedWhenAnItemsAmountIsNoMoneyText() {
        expect("/catalog/elektronika?page=1&sort=relevance", answered(200,
                CATALOG_PAGE.replace("\"price\": \"85,67\"", "\"price\": \"osiemdziesiąt\"")));

        assertThatThrownBy(() -> read(ProviderFault.none).readCatalog("elektronika", 1, "relevance"))
                .isInstanceOf(ProviderUnreadable.class)
                .hasMessageContaining("osiemdziesiąt");
    }

    @Test
    void answersAReadFailedWhenTheBodyIsNoJSON() {
        expect("/catalog/elektronika?page=1&sort=relevance", answered(200, "<html>a proxy</html>"));

        assertThatThrownBy(() -> read(ProviderFault.none).readCatalog("elektronika", 1, "relevance"))
                .isInstanceOf(ProviderUnreadable.class)
                .hasMessageContaining("does not model");
    }

    @Test
    void answersAReadFailedWhenTheFaultNeverAnswers() {
        assertThatThrownBy(() -> read(ProviderFault.unavailable).readCatalog("elektronika", 1, "relevance"))
                .isInstanceOfSatisfying(ProviderUnreadable.class,
                        failed -> assertThat(failed.reason()).isEqualTo(ProviderUnreadable.Reason.unanswered));
        provider.verify();
    }

    @Test
    void refusesAPageReadThatNamesNoCategoryOrNoQuery() {
        assertThatThrownBy(() -> read(ProviderFault.none).readCatalog(" ", 1, "relevance"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("category");
        assertThatThrownBy(() -> read(ProviderFault.none).readSearch(null, 1, "relevance", Map.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("query");
    }

    private void expect(String route, DefaultResponseCreator answer) {
        provider.expect(requestTo(ProviderFixture.BASE_URL + route)).andRespond(answer);
    }

    private ProviderResultSetClient read(ProviderFault fault) {
        return ProviderFixture.resultSetRead(builder.build(), fault);
    }

    private static DefaultResponseCreator answered(int status, String body) {
        return withStatus(HttpStatusCode.valueOf(status)).contentType(MediaType.APPLICATION_JSON).body(body);
    }

    /** Element 09's sixth golden as the facts this slice carries: two facets and two offers, no derived count. */
    public static final class ProviderResultSetFixture {

        private ProviderResultSetFixture() {
        }

        static ProviderResultSetClient.Page theCategoryPage() {
            return new ProviderResultSetClient.Page(null, 2000, 1, "relevance",
                    List.of(new ProviderResultSetClient.Facet("Stan", "nowe", 1916),
                            new ProviderResultSetClient.Facet("Stan", "odnowione", 84)),
                    List.of(new ProviderResultSetClient.Item("17215270927",
                                    "UGREEN Hub Adapter Stacja Revodok USB-C", new Money(85670, "PLN"),
                                    ItemAvailability.available),
                            new ProviderResultSetClient.Item("15817326864", "UGREEN Nexode Air 65W szara",
                                    new Money(97930, "PLN"), ItemAvailability.available)));
        }
    }
}
