package shop.shopping.checkout;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.context.WebApplicationContext;

import shop.shopping.FixedClockFixture;
import shop.shopping.HttpFixture;
import shop.shopping.IntegrationTest;
import shop.shopping.JsonAssert;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static shop.shopping.checkout.CheckoutApiFixture.ANOTHER_CUSTOMER;
import static shop.shopping.checkout.CheckoutApiFixture.BASKET_ID;
import static shop.shopping.checkout.CheckoutApiFixture.routesOf;

/**
 * Element 11 §Ownership over all four routes: {@code SCOPE_customer} says <em>a</em> customer, never <em>this</em> customer, so a
 * checkout somebody else's basket opened answers {@code 404 CHECKOUT_NOT_FOUND} carrying the {@code basketId} — never {@code 403},
 * which would confirm that the basket exists (basket 07 §Ownership, D68).
 *
 * <p>The four refusals are asserted one by one because each route reads ownership before it decides anything: a stranger cannot
 * learn a state, a total, a delivery option or whether a revision is stale, and the row a stranger aimed at is byte-identical
 * afterwards.
 */
@IntegrationTest
@Import({FixedClockFixture.class, CheckoutApiFixture.Ports.class})
class CheckoutOwnershipTest {

    private static final String NOT_FOUND = """
            { "error": "CHECKOUT_NOT_FOUND", "basketId": "B-7f3a" }
            """;

    @Autowired
    WebApplicationContext context;

    @Autowired
    CheckoutProcessRepository checkouts;

    @Autowired
    CheckoutApiFixture.Ports.Fulfilment fulfilment;

    MockMvc mvc;

    @BeforeEach
    void anotherCustomersCheckout() {
        mvc = routesOf(context);
        fulfilment.forget();
        checkouts.save(CheckoutProcessFixture.aFilledCheckout());
    }

    @Test
    void hidesTheCheckoutFromTheReadOfAnotherCustomer() throws Exception {
        assertNotFound(get("/checkouts/{basketId}", BASKET_ID));
    }

    @Test
    void hidesTheCheckoutFromTheDeliveryOfAnotherCustomer() throws Exception {
        assertNotFound(patch("/checkouts/{basketId}/delivery", BASKET_ID).contentType(APPLICATION_JSON).content("""
                { "methodCode": "ALLEGRO_ONE_BOX", "location": { "kind": "PICKUP_POINT", "pointId": "POINT-WRO-001" } }
                """));
        assertThat(checkouts.get(BASKET_ID)).get()
                .satisfies(checkout -> assertThat(checkout.toSnapshot().delivery())
                        .isEqualTo(CheckoutProcessFixture.aCourierChoice()));
    }

    @Test
    void hidesTheCheckoutFromTheRecipientOfAnotherCustomer() throws Exception {
        assertNotFound(patch("/checkouts/{basketId}/recipient", BASKET_ID).contentType(APPLICATION_JSON).content("""
                {
                  "name": "Celina Klient",
                  "phone": "+48504773082",
                  "address": { "street": "Żwirki i Wigury 7/9", "city": "Wrocław", "postalCode": "54-621", "country": "PL" },
                  "invoice": { "needed": false }
                }
                """));
        assertThat(checkouts.get(BASKET_ID)).get()
                .satisfies(checkout -> assertThat(checkout.toSnapshot().recipient())
                        .isEqualTo(CheckoutProcessFixture.aRecipient()));
    }

    @Test
    void hidesTheCheckoutFromTheConfirmationOfAnotherCustomer() throws Exception {
        assertNotFound(post("/checkouts/{basketId}/confirmation", BASKET_ID).contentType(APPLICATION_JSON)
                .content("{ \"revision\": 7 }"));
        assertThat(fulfilment.handedOver()).isEmpty();
        assertThat(checkouts.get(BASKET_ID)).get()
                .satisfies(checkout -> assertThat(checkout.toSnapshot().state()).isEqualTo(CheckoutState.open));
    }

    private void assertNotFound(MockHttpServletRequestBuilder request) throws Exception {
        MockHttpServletResponse response = HttpFixture.asCustomer(mvc, ANOTHER_CUSTOMER, request);

        assertThat(response.getStatus()).isEqualTo(404);
        JsonAssert.assertThat(HttpFixture.body(response)).isExactlyLike(NOT_FOUND);
    }
}
