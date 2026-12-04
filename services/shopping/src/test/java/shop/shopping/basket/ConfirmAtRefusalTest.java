package shop.shopping.basket;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import shop.shopping.FixedClockFixture;
import shop.shopping.HttpFixture;
import shop.shopping.IntegrationTest;
import shop.shopping.JsonAssert;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static shop.shopping.basket.BasketFixture.FIRST_OFFER;

/**
 * Element 12 RULE-4's probe as the basket's routes read it: {@code confirm_at} names the instant the estimate is computed from while
 * {@code browsing.estimate.confirm-at-probe} is {@code true}, and a text no calendar time reads is the caller's argument rather than
 * a failed calculation — the service's one advice answers it {@code 400} naming the parameter, the same answer the offer route gives
 * the same text ({@code browsing/OfferControllerTest}).
 *
 * <p>The flag is on here and off in {@link BasketControllerTest}, which is the difference between the two: an ignored probe is never
 * parsed, so only a deployment that honours it can refuse what it cannot read.
 */
@IntegrationTest
@Import({FixedClockFixture.class, BasketEstimateConfiguration.class})
@TestPropertySource(properties = {"basket.delivery.rate=9990", "basket.delivery.free-when-smart=true",
        "browsing.estimate.confirm-at-probe=true"})
class ConfirmAtRefusalTest {

    @Autowired
    WebApplicationContext context;
    @Autowired
    OfferCatalog offers;

    MockMvc mvc;
    String customer;
    String basketId;

    @BeforeEach
    void buildsTheBasketOfOneCustomer() throws Exception {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        ((FixtureOfferCatalog) offers).sells(FIRST_OFFER, 5);
        customer = HttpFixture.aCustomer();
        basketId = (String) HttpFixture.json(
                HttpFixture.asCustomer(mvc, customer, get("/baskets")), "$.baskets[0].basketId");
        HttpFixture.asCustomer(mvc, customer, patch("/baskets/{basketId}/items/{offerId}", basketId, FIRST_OFFER)
                .contentType(APPLICATION_JSON).content("{\"quantity\": 1}"));
    }

    @Test
    void refusesAProbeNoCalendarTimeReads() throws Exception {
        MockHttpServletResponse response = HttpFixture.asCustomer(mvc, customer,
                get("/baskets/{basketId}", basketId).param("confirm_at", "yesterday"));

        assertThat(response.getStatus()).isEqualTo(400);
        JsonAssert.assertThat(HttpFixture.body(response)).isExactlyLike("""
                { "errors": [ { "field": "confirm_at", "message": "a probe names a local date time as 2026-12-02T17:40" } ] }""");
    }
}
