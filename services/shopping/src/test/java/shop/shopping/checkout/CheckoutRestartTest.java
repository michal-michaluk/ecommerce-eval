package shop.shopping.checkout;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.util.Map;

import shop.shopping.FixedClockFixture;
import shop.shopping.HttpFixture;
import shop.shopping.IntegrationTest;
import shop.shopping.JsonAssert;
import shop.shopping.handover.CheckoutHandover;
import shop.shopping.handover.CheckoutHandovers;
import shop.shopping.handover.HandoverFixture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static shop.shopping.checkout.CheckoutApiFixture.BASKET_ID;
import static shop.shopping.checkout.CheckoutApiFixture.CUSTOMER_ID;
import static shop.shopping.checkout.CheckoutApiFixture.routesOf;

/**
 * DoD29 and DoD30 against the row and not the process: an order survives everything that is not the database, and the recipient of
 * that order is what the customer's next checkout resolves to.
 *
 * <p>Nothing runs in the test's transaction, because a restart is the point: each request commits its own work, the row is then read
 * back through the repository and through {@code GET}, and both must answer the same {@code state}, delivery choice, recipient, order
 * body and {@code paidTotal} the freeze stored (element 15 §Change list, D35). The order body is asserted from {@code order_body}
 * itself, because it is what a {@code confirmed} retry re-sends byte-identically (RULE-12).
 *
 * <p><strong>The next visit resolves the recipient the order wrote.</strong> {@code ordered} stores the customer's last used
 * recipient ({@code last_recipient}) in the same transaction, and the next checkout of that customer answers it — the prefill is
 * resolved on the read and never stored, so the row it prefills still holds no recipient until the customer saves one (element 05
 * RULE-1, RULE-8, element 15 T8, D14, D42).
 */
@IntegrationTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import({FixedClockFixture.class, CheckoutApiFixture.Ports.class})
class CheckoutRestartTest {

    private static final String ANOTHER_BASKET = "B-9c41";

    @Autowired
    WebApplicationContext context;

    @Autowired
    CheckoutProcessRepository checkouts;

    @Autowired
    LastRecipientStore lastRecipients;

    @Autowired
    CheckoutHandovers handovers;

    @Autowired
    CheckoutApiFixture.Ports farSide;

    @Autowired
    JdbcTemplate jdbc;

    MockMvc mvc;

    @BeforeEach
    void anEmptyDatabaseAndAnAcceptingFarSide() {
        mvc = routesOf(context);
        farSide.forget();
        forgetEverything();
    }

    @AfterEach
    void leavesNoCheckoutBehind() {
        forgetEverything();
    }

    @Test
    void answersTheFrozenCheckoutFromTheRowAfterARestart() throws Exception {
        checkouts.save(CheckoutProcessFixture.aFilledCheckout());
        String orderHash = (String) HttpFixture.json(confirm(), "$.order.orderHash");

        Map<String, Object> row = theRow();
        CheckoutProcess held = checkouts.get(BASKET_ID).orElseThrow().toSnapshot();

        assertThat(held.state()).isEqualTo(CheckoutState.ordered);
        assertThat(held.delivery()).isEqualTo(CheckoutProcessFixture.aCourierChoice());
        assertThat(held.recipient()).isEqualTo(CheckoutProcessFixture.aRecipient());
        assertThat(held.orderHash()).isEqualTo(orderHash);
        assertThat(held.paidTotal().amount()).isEqualTo(114880);
        assertThat(held.processingId()).isEqualTo(CheckoutApiFixture.PROCESSING_ID);
        assertThat(row).containsEntry("state", "ordered").containsEntry("paid_total", 114880L)
                .containsEntry("order_hash", orderHash);
        assertThat(row.get("order_body").toString()).contains(orderHash);
        JsonAssert.assertThat(HttpFixture.body(read())).hasFieldsLike("""
                {
                  "state": "ordered",
                  "paidTotal": { "amount": 114880, "currency": "PLN", "kind": "charge" },
                  "order": {
                    "orderHash": "%s",
                    "placedAt": "2026-11-26T10:00:00Z",
                    "fulfilment": { "processingId": "OP-2026-0002", "state": "pending", "duplicate": false }
                  },
                  "delivery": { "methodCode": "COURIER" },
                  "recipient": { "name": "Jan Kowalski", "phone": "+48512345678" },
                  "guard": { "ready": true, "reasons": [], "missing": [] }
                }
                """.formatted(orderHash));
    }

    @Test
    void remembersTheRecipientForTheCustomersNextCheckout() throws Exception {
        checkouts.save(CheckoutProcessFixture.aFilledCheckout());
        confirm();

        CheckoutHandover opened = handovers.accept(HandoverFixture.aHandoverOf(ANOTHER_BASKET, 1));

        assertThat(opened.checkoutId()).matches("CO-[0-9a-f]{8}");
        assertThat(lastRecipients.recipientOf(CUSTOMER_ID)).contains(CheckoutProcessFixture.aRecipient());
        JsonAssert.assertThat(HttpFixture.body(read(ANOTHER_BASKET))).hasFieldsLike("""
                {
                  "basketId": "B-9c41",
                  "state": "open",
                  "revision": 1,
                  "recipient": {
                    "name": "Jan Kowalski",
                    "phone": "+48512345678",
                    "address": {
                      "street": "ul. Mineralna 5", "city": "Kraków", "postalCode": "30-001", "country": "PL"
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
        assertThat(checkouts.get(ANOTHER_BASKET).orElseThrow().toSnapshot().recipient()).isNull();
    }

    private MockHttpServletResponse confirm() throws Exception {
        return CheckoutApiFixture.asCustomer(mvc, post("/checkouts/{basketId}/confirmation", BASKET_ID)
                .contentType(APPLICATION_JSON).content("{ \"revision\": 7 }"));
    }

    private MockHttpServletResponse read() throws Exception {
        return read(BASKET_ID);
    }

    private MockHttpServletResponse read(String basketId) throws Exception {
        return CheckoutApiFixture.asCustomer(mvc, get("/checkouts/{basketId}", basketId));
    }

    private Map<String, Object> theRow() {
        return jdbc.queryForMap("""
                select state, order_hash, order_body::text as order_body, paid_total
                from checkout_process where basket_id = ?""", BASKET_ID);
    }

    private void forgetEverything() {
        jdbc.update("delete from checkout_process");
        jdbc.update("delete from last_recipient");
    }
}
