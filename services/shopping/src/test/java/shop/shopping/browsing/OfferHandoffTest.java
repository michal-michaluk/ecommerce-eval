package shop.shopping.browsing;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import shop.shopping.HttpFixture;
import shop.shopping.IntegrationTest;
import shop.shopping.JsonAssert;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;

/**
 * Element 15's handoff over the routes that now exist: {@code DODAJ DO KOSZYKA} on the offer page writes nothing new — it makes the
 * two calls element 15 §"The one behaviour a PDP must know" states, and the second one is what the customer sees. The page answers
 * first and names the offer number; {@code GET /baskets} answers the basket identity a cold page does not hold (D29 creates it);
 * {@code PATCH /baskets/{basketId}/items/{offerId}} adds that number and answers the whole basket (RULE-2, RULE-4).
 *
 * <p>The provider is {@link ProviderHttpFixture}'s socket, so the page reads a document the contract states, and the basket store is
 * the real one, so the identity the first call answers is a row PostgreSQL holds and the second call is a real write. The basket
 * reads its offers through element 08's adapter (D38), which this increment still wires as a fixture, so <strong>this test states its
 * own basket-side seed</strong> ({@code basket.offer-fixture.*} below) for the offer the provider serves, with the provider document's
 * own numbers — a page and a basket can then only disagree if one of them is wrong. The deployed ConfigMap sells its own offers
 * ({@code OF-1001} and its neighbours) and none of the browsing ones, so what is proven here is the handoff given an aligned seed, not
 * the handoff a cluster performs today: closing that gap is D38's, not this element's.
 *
 * <p>{@code GET /catalog}, {@code GET /search} and {@code GET /offers} open no basket (D28: one route, one meaning, and the basket's
 * own auto-create stays the only place a basket comes into being) — the count below is the store's, taken either side of the reads.
 */
@IntegrationTest
@TestPropertySource(properties = {
        "basket.delivery.rate=7770",
        "basket.delivery.free-when-smart=false",
        "basket.offer-fixture.offers[0].id=17215270927",
        "basket.offer-fixture.offers[0].seller=Oficjalny sklep UGREEN",
        "basket.offer-fixture.offers[0].title=UGREEN Hub Adapter Stacja Revodok USB-C Do 3xUSB USB-C HDMI 4K 30Hz PD 100W",
        "basket.offer-fixture.offers[0].picture=https://mock-provider/offers/17215270927.jpg",
        "basket.offer-fixture.offers[0].list-price=85670",
        "basket.offer-fixture.offers[0].current-price=85670",
        "basket.offer-fixture.offers[0].discount=0",
        "basket.offer-fixture.offers[0].currency=PLN",
        "basket.offer-fixture.offers[0].warehouse=WAW-1",
        "basket.offer-fixture.offers[0].answers[0].stock=9"})
class OfferHandoffTest {

    /** Element 09 step 1's offer: the number the provider double serves, and the seed above states the same one. */
    private static final String OFFER = "17215270927";

    /** The prices of it: what the page prints, and the fine units a basket amount is in — one amount, two vocabularies (D22). */
    private static final String THE_PRINTED_PRICE = "85,67";
    private static final long THE_PRICE = 85670;

    /**
     * What one seller shipment costs, stated by this test and neither the shipped default ({@code 9 990}) nor the integration
     * profile's own non-default — the page quotes it and the basket charges it from the one bean that binds it, so the pair below can
     * only agree if no second rate table exists.
     */
    private static final String THE_PRINTED_DELIVERY = "7,77";
    private static final long THE_DELIVERY = 7770;

    private static final int ONE_BASKET = 1;

    private static final String AN_OFFER_NOBODY_SERVES = "00000000000";
    private static final String A_BASKET_NOBODY_OPENED = "B-0000";

    private static final ProviderHttpFixture PROVIDER = ProviderHttpFixture.starting();

    @Autowired
    WebApplicationContext context;

    @Autowired
    JdbcTemplate jdbc;

    MockMvc mvc;

    String customer;

    @DynamicPropertySource
    static void providerAddress(DynamicPropertyRegistry registry) {
        registry.add("browsing.provider.base-url", PROVIDER::baseUrl);
    }

    @BeforeEach
    void readsAsACustomer() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        customer = HttpFixture.aCustomer();
        PROVIDER.forgetReads();
    }

    @AfterAll
    static void stopsTheProvider() {
        PROVIDER.stop();
    }

    /** The two calls of a cold page, in order: the number the page names, then the basket the first call opened (RULE-2, RULE-4). */
    @Test
    void addsTheOfferThePageNamedToTheBasketTheFirstCallOpened() throws Exception {
        String offered = theNumberThePageShows();
        String basketId = theIdentityTheCustomerHolds();

        MockHttpServletResponse added = setQuantity(basketId, offered);

        assertThat(added.getStatus()).isEqualTo(200);
        JsonAssert.assertThat(HttpFixture.body(added)).hasFieldsLike("""
                {
                  "basketId": "%s",
                  "state": "active",
                  "currency": "PLN",
                  "items": [
                    {
                      "offerId": "%s",
                      "seller": "Oficjalny sklep UGREEN",
                      "title": "UGREEN Hub Adapter Stacja Revodok USB-C Do 3xUSB USB-C HDMI 4K 30Hz PD 100W",
                      "quantity": 1,
                      "selected": true,
                      "availability": { "status": "available", "stale": false },
                      "currentPrice": { "amount": %d, "currency": "PLN", "kind": "charge" },
                      "lineTotal": { "amount": %d, "currency": "PLN", "kind": "charge" }
                    }
                  ],
                  "shipments": [
                    { "seller": "Oficjalny sklep UGREEN", "items": ["%s"],
                      "delivery": { "amount": %d, "currency": "PLN", "kind": "charge" } }
                  ],
                  "totals": {
                    "productValue": { "amount": %d, "currency": "PLN", "kind": "charge" },
                    "delivery": { "amount": %d, "currency": "PLN", "kind": "charge" },
                    "totalWithDelivery": { "amount": %d, "currency": "PLN", "kind": "charge" }
                  },
                  "deliveryEstimates": [ { "seller": "Oficjalny sklep UGREEN" } ]
                }""", basketId, offered, THE_PRICE, THE_PRICE, offered, THE_DELIVERY,
                THE_PRICE, THE_DELIVERY, THE_PRICE + THE_DELIVERY);
        assertThat(PROVIDER.calls()).filteredOn(call -> call.path().startsWith("/offers/"))
                .containsExactly(new ProviderHttpFixture.Call("GET", "/offers/" + offered));
        assertThat(basketsInStore()).isEqualTo(ONE_BASKET);
    }

    /** A {@code basketId} the first call did not answer is no basket, so the add is refused in the basket's own terms. */
    @Test
    void refusesTheAddToABasketTheFirstCallNeverAnswered() throws Exception {
        MockHttpServletResponse response = setQuantity(A_BASKET_NOBODY_OPENED, OFFER);

        assertThat(response.getStatus()).isEqualTo(404);
        JsonAssert.assertThat(HttpFixture.body(response)).isExactlyLike("""
                { "error": "BASKET_NOT_FOUND", "basketId": "B-0000" }""");
    }

    /** An offer no page serves is refused by the basket, which is the only authority on its content — and asks no page (RULE-3). */
    @Test
    void refusesAnOfferNoPageServesInTheBasketsOwnVocabulary() throws Exception {
        String basketId = theIdentityTheCustomerHolds();
        PROVIDER.forgetReads();

        MockHttpServletResponse response = setQuantity(basketId, AN_OFFER_NOBODY_SERVES);

        assertThat(response.getStatus()).isEqualTo(404);
        JsonAssert.assertThat(HttpFixture.body(response)).isExactlyLike("""
                { "error": "OFFER_NOT_FOUND", "offerId": "00000000000" }""");
        assertThat(PROVIDER.reads()).isZero();
    }

    /** No route a customer reads before the basket opens one: the pages answer, the store keeps no row (D28). */
    @Test
    void opensNoBasketOnAnyRouteACustomerReadsBeforeIt() throws Exception {
        assertThat(basketsInStore()).isZero();

        assertThat(read("/offers/" + OFFER).getStatus()).isEqualTo(200);
        assertThat(read("/catalog/elektronika?page=1").getStatus()).isEqualTo(200);
        assertThat(read("/search?q=iPhone+charger&page=1").getStatus()).isEqualTo(200);

        assertThat(basketsInStore()).isZero();
        assertThat(read("/baskets").getStatus()).isEqualTo(200);
        assertThat(basketsInStore()).isEqualTo(ONE_BASKET);
    }

    private String theNumberThePageShows() throws Exception {
        MockHttpServletResponse page = read("/offers/" + OFFER);

        assertThat(page.getStatus()).isEqualTo(200);
        assertThat(HttpFixture.json(page, "$.identity.offer_number")).isEqualTo(OFFER);
        assertThat(HttpFixture.json(page, "$.price.current")).isEqualTo(THE_PRINTED_PRICE);
        assertThat(HttpFixture.json(page, "$.eta.cost.amount")).isEqualTo(THE_PRINTED_DELIVERY);
        return (String) HttpFixture.json(page, "$.identity.offer_number");
    }

    private String theIdentityTheCustomerHolds() throws Exception {
        MockHttpServletResponse baskets = read("/baskets");

        assertThat(baskets.getStatus()).isEqualTo(200);
        assertThat((Iterable<?>) HttpFixture.json(baskets, "$.baskets")).hasSize(ONE_BASKET);
        return (String) HttpFixture.json(baskets, "$.baskets[0].basketId");
    }

    private MockHttpServletResponse setQuantity(String basketId, String offerId) throws Exception {
        return HttpFixture.asCustomer(mvc, customer, patch("/baskets/{basketId}/items/{offerId}", basketId, offerId)
                .contentType(APPLICATION_JSON).content("""
                        { "quantity": 1 }"""));
    }

    private MockHttpServletResponse read(String route) throws Exception {
        return HttpFixture.asCustomer(mvc, customer, get(route));
    }

    private int basketsInStore() {
        return jdbc.queryForObject("select count(*) from basket where customer_id = ? and active = true",
                Integer.class, customer);
    }
}
