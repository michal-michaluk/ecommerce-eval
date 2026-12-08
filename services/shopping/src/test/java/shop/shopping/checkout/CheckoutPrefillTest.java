package shop.shopping.checkout;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.context.WebApplicationContext;

import shop.shopping.FixedClockFixture;
import shop.shopping.HttpFixture;
import shop.shopping.IntegrationTest;
import shop.shopping.JsonAssert;
import shop.shopping.handover.HandoverFixture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static shop.shopping.checkout.CheckoutApiFixture.BASKET_ID;
import static shop.shopping.checkout.CheckoutApiFixture.CUSTOMER_ID;
import static shop.shopping.checkout.CheckoutApiFixture.routesOf;

@IntegrationTest
@Import({FixedClockFixture.class, CheckoutApiFixture.Ports.class})
class CheckoutPrefillTest {

    private static final String NEXT_BASKET = "B-9c41";

    private static final String NEXT_CHECKOUT_ID = "CO-5e21b9a4";

    @Autowired
    WebApplicationContext context;

    @Autowired
    CheckoutProcessRepository checkouts;

    @Autowired
    LastRecipientStore lastRecipients;

    @Autowired
    CheckoutApiFixture.Ports farSide;

    @Autowired
    CheckoutApiFixture.Ports.Crm customers;

    @Autowired
    JdbcTemplate jdbc;

    MockMvc mvc;

    @BeforeEach
    void aSecondCheckoutOfTheCustomerHoldingNoRecipient() {
        mvc = routesOf(context);
        farSide.forget();
        jdbc.update("delete from last_recipient");
        checkouts.save(CheckoutProcessEditor.open(HandoverFixture.aHandoverOf(NEXT_BASKET, 1), NEXT_CHECKOUT_ID));
    }

    @AfterEach
    void leavesNoFakeOrStoreRowBehind() {
        farSide.forget();
        jdbc.update("delete from last_recipient");
    }

    @Test
    void prefillsTheRecipientTheCustomerLastUsedAndStoresNone() throws Exception {
        lastRecipients.remember(CUSTOMER_ID, CheckoutProcessFixture.aRecipient());
        customers.knows(CheckoutProcessFixture.aCustomerProfile());

        JsonAssert.assertThat(HttpFixture.body(read(NEXT_BASKET))).hasFieldsLike("""
                {
                  "basketId": "B-9c41",
                  "state": "open",
                  "recipient": {
                    "name": "Jan Kowalski",
                    "phone": "+48512345678",
                    "address": {
                      "street": "ul. Mineralna 5", "city": "Kraków", "postalCode": "30-001", "country": "PL"
                    },
                    "invoice": { "needed": false, "buyerName": null, "nip": null }
                  }
                }
                """);
        assertThat(checkouts.get(NEXT_BASKET).orElseThrow().toSnapshot().recipient()).isNull();
    }

    @Test
    void prefillsTheRecipientTheCustomerLastUsedWithoutItsInvoiceHalf() throws Exception {
        lastRecipients.remember(CUSTOMER_ID, CheckoutProcessFixture.anInvoicedRecipient());

        JsonAssert.assertThat(HttpFixture.body(read(NEXT_BASKET))).hasFieldsLike("""
                {
                  "recipient": {
                    "name": "Jan Kowalski",
                    "phone": "+48512345678",
                    "invoice": { "needed": false, "buyerName": null, "nip": null }
                  }
                }
                """);
    }

    @Test
    void fallsBackToTheCustomerDataWhenTheStoreHoldsNothing() throws Exception {
        customers.knows(CheckoutProcessFixture.aCustomerProfile());

        JsonAssert.assertThat(HttpFixture.body(read(NEXT_BASKET))).hasFieldsLike("""
                {
                  "recipient": {
                    "name": "Celina Klient",
                    "phone": "+48504773082",
                    "address": {
                      "street": "Żwirki i Wigury 7/9", "city": "Wrocław", "postalCode": "54-621", "country": "PL"
                    },
                    "invoice": { "needed": false, "buyerName": null, "nip": null }
                  },
                  "guard": {
                    "ready": false,
                    "reasons": ["DELIVERY_NOT_CHOSEN", "RECIPIENT_MISSING"],
                    "missing": ["recipient"]
                  }
                }
                """);
    }

    @Test
    void leavesTheComponentTheCustomerDataDidNotStateAbsent() throws Exception {
        customers.knows(CheckoutProcessFixture.aCustomerProfileWithoutAPhoneAndAnAddress());

        JsonAssert.assertThat(HttpFixture.body(read(NEXT_BASKET))).hasFieldsLike("""
                {
                  "recipient": {
                    "name": "Celina Klient",
                    "phone": null,
                    "address": null,
                    "invoice": { "needed": false, "buyerName": null, "nip": null }
                  }
                }
                """);
    }

    @Test
    void leavesTheBlockEmptyWhenTheCustomerDataDoesNotAnswer() throws Exception {
        customers.doesNotAnswer();

        MockHttpServletResponse response = read(NEXT_BASKET);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(HttpFixture.json(response, "$.recipient")).isNull();
        JsonAssert.assertThat(HttpFixture.body(response)).hasFieldsLike("""
                { "guard": { "ready": false, "missing": ["recipient"] } }
                """);
    }

    @Test
    void neverReplacesTheRecipientTheCheckoutAlreadyHolds() throws Exception {
        checkouts.save(CheckoutProcessFixture.aFilledCheckout());
        lastRecipients.remember(CUSTOMER_ID, CheckoutProcessFixture.anInvoicedRecipient());
        customers.knows(CheckoutProcessFixture.aCustomerProfile());

        JsonAssert.assertThat(HttpFixture.body(read(BASKET_ID))).hasFieldsLike("""
                {
                  "recipient": {
                    "name": "Jan Kowalski",
                    "phone": "+48512345678",
                    "invoice": { "needed": false, "buyerName": null, "nip": null }
                  }
                }
                """);
    }

    private MockHttpServletResponse read(String basketId) throws Exception {
        return CheckoutApiFixture.asCustomer(mvc, get("/checkouts/{basketId}", basketId));
    }
}
