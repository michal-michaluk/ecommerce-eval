package shop.shopping.browsing;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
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
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * {@code GET /offers/{offerNumber}} over the real chain, against the four steps of {@code prototypes/offer-api.prove.md}
 * (element 12): element 04's object and element 06's sentence in one answer, the page of an out-of-stock offer kept with the date
 * hidden, the named refusal of an offer nobody sells, and the caller without the scope refused before any read.
 *
 * <p>The probe is honoured here ({@code browsing.estimate.confirm-at-probe}), so step 1 asserts the date the golden states instead
 * of one that moves every midnight (RULE-4, D26); {@link OfferProbeClockTest} proves the same flag ignoring the same parameter when
 * it is off. The delivery rate is the capture's — {@code 9,99 a shipment, free on SMART} — which the golden's {@code 0,00} beside
 * {@code SMART} is written from.
 */
@IntegrationTest
@TestPropertySource(properties = {"browsing.estimate.confirm-at-probe=true", "basket.delivery.rate=9990",
        "basket.delivery.free-when-smart=true"})
class OfferControllerTest {

    private static final ProviderHttpFixture PROVIDER = ProviderHttpFixture.starting();

    @Autowired
    WebApplicationContext context;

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

    /** Step 1: the page is painted by one request — the content and the delivery sentence together (RULE-1). */
    @Test
    void answersAnOfferWithItsContentAndItsDeliverySentence() throws Exception {
        MockHttpServletResponse response = read("/offers/17215270927?confirm_at=2026-12-02T17:40");

        assertThat(response.getStatus()).isEqualTo(200);
        JsonAssert.assertThat(HttpFixture.body(response)).isExactlyLike("""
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
                  "seller": { "name": "Oficjalny sklep UGREEN", "account_type": "company", "recommends": "99,5" },
                  "eta": {
                    "eta_date": "2026-12-03",
                    "line_shown": true,
                    "cutoff": "kup do 18:00",
                    "cost": { "amount": "0,00", "currency": "PLN" },
                    "free_when": "SMART"
                  }
                }""");
    }

    /** Step 2: an offer that cannot be shipped keeps its page, and the missing date travels inside the body (RULE-2, RULE-3). */
    @Test
    void keepsThePageOfAnOutOfStockOfferAndHidesTheDate() throws Exception {
        MockHttpServletResponse response = read("/offers/OUT-0001");

        assertThat(response.getStatus()).isEqualTo(200);
        JsonAssert.assertThat(HttpFixture.body(response)).isExactlyLike("""
                {
                  "identity": {
                    "offer_number": "OUT-0001",
                    "title": "seeded out-of-stock offer",
                    "brand": null,
                    "condition": null,
                    "breadcrumb": []
                  },
                  "variants": { "attributes": [], "selected": [], "offered": null },
                  "price": { "current": "19,99", "prior": null, "badge": null },
                  "availability": "outOfStock",
                  "seller": { "name": "seeded seller", "account_type": "company", "recommends": null },
                  "eta": { "line_shown": false, "eta_date": null, "reason": "OUT_OF_STOCK" }
                }""");
    }

    /** Step 3: an offer nobody sells is a named refusal carrying the number that was asked for (RULE-3). */
    @Test
    void refusesAnOfferNobodySells() throws Exception {
        MockHttpServletResponse response = read("/offers/00000000000");

        assertThat(response.getStatus()).isEqualTo(404);
        JsonAssert.assertThat(HttpFixture.body(response)).isExactlyLike("""
                { "error": "OFFER_NOT_FOUND", "offerId": "00000000000" }""");
    }

    /** Step 4: the scope is demanded before the handler runs, so an unknown offer is never even looked up (RULE-4). */
    @Test
    void refusesACallerWithoutTheScopeBeforeAnyRead() throws Exception {
        MockHttpServletResponse response = HttpFixture.anonymous(mvc, get("/offers/17215270927"));

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getContentAsString()).isEmpty();
        assertThat(PROVIDER.reads()).isZero();
    }

    /**
     * A {@code confirm_at} the deployment honours and no calendar time reads is the caller's argument, not a failed calculation: the
     * route answers {@code 400} naming the parameter, never the uncoded {@code 500} a parse behind no handler leaves (RULE-4,
     * {@code http.rejection-status}).
     */
    @Test
    void refusesAProbeNoCalendarTimeReads() throws Exception {
        MockHttpServletResponse response = read("/offers/17215270927?confirm_at=yesterday");

        assertThat(response.getStatus()).isEqualTo(400);
        JsonAssert.assertThat(HttpFixture.body(response)).isExactlyLike("""
                { "errors": [ { "field": "confirm_at", "message": "a probe names a local date time as 2026-12-02T17:40" } ] }""");
    }

    private MockHttpServletResponse read(String route) throws Exception {
        return HttpFixture.asCustomer(mvc, customer, get(route));
    }
}
