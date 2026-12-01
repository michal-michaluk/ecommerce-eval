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

/**
 * DoD30 and element 05 RULE-1/RULE-8: the recipient block the next visit's form opens with — the customer's last used recipient
 * first, the CRM read only when that store is empty, and nothing of it ever stored.
 *
 * <p>Every test seeds one checkout holding no recipient, which is the only state a prefill is resolved in, and reads it through
 * element 11's own route. What the assertions separate is what the two sources answer, so the order between them is falsifiable: the
 * store's recipient is {@code Jan Kowalski} of {@code ul. Mineralna 5} and the CRM's is {@code Celina Klient} of
 * {@code Żwirki i Wigury 7/9} (element 13 §Fixture adapter). The address is asserted with {@code city} and {@code postalCode} in
 * their own slots, because the two records spell the same four components in a different order and the prefill maps them by name
 * (D40).
 *
 * <p><strong>A prefill is a form, not a saved fact.</strong> The row the read answered still holds no recipient — the customer's save
 * is what stores one — and element 10's {@code guard} keeps judging that held value, so a prefill never promises a confirmation the
 * row could not compose (RULE-8).
 */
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

    /**
     * The reader cleans up whatever it seeded: the CRM fake answers profiles here, and a class that runs next must not inherit one
     * (its own {@code @BeforeEach} also clears the store, so this class needs no other class's {@code @AfterEach}).
     */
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
