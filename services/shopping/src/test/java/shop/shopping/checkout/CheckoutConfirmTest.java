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

import java.util.List;
import java.util.Map;

import shop.shopping.FixedClockFixture;
import shop.shopping.HttpFixture;
import shop.shopping.IntegrationTest;
import shop.shopping.JsonAssert;
import shop.shopping.order.Order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static shop.shopping.checkout.CheckoutApiFixture.BASKET_ID;
import static shop.shopping.checkout.CheckoutApiFixture.CUSTOMER_ID;
import static shop.shopping.checkout.CheckoutApiFixture.FIRST_OFFER;
import static shop.shopping.checkout.CheckoutApiFixture.PROCESSING_ID;
import static shop.shopping.checkout.CheckoutApiFixture.routesOf;

/**
 * Element 11 §4 over the real chain: the seven steps in their own order, the freeze point after the payment confirmation, the
 * {@code 201}/{@code 200} idempotency and every refusal that leaves the checkout where it was.
 *
 * <p>Each test seeds one checkout at one point of its lifecycle and drives the one route. What the refusals are asserted against is
 * the row, not the answer alone: a refusal <em>before</em> step 5 leaves it {@code open} with the recipient and the delivery intact
 * (element 03 RULE-9, RULE-13), a definite fulfilment refusal returns it to {@code open} with the four frozen fields cleared (D38),
 * and an unknown outcome leaves it {@code confirmed} with its order frozen so the retry re-sends the same {@code orderHash}
 * (RULE-12).
 */
@IntegrationTest
@Import({FixedClockFixture.class, CheckoutApiFixture.Ports.class})
class CheckoutConfirmTest {

    private static final String CONFIRMATION = """
            { "revision": 7 }
            """;

    @Autowired
    WebApplicationContext context;

    @Autowired
    CheckoutProcessRepository checkouts;

    @Autowired
    LastRecipientStore lastRecipients;

    @Autowired
    CheckoutApiFixture.Ports farSide;

    @Autowired
    CheckoutApiFixture.Ports.Offers offers;

    @Autowired
    CheckoutApiFixture.Ports.Policies policies;

    @Autowired
    CheckoutApiFixture.Ports.Payments payments;

    @Autowired
    CheckoutApiFixture.Ports.Fulfilment fulfilment;

    @Autowired
    CheckoutApiFixture.Ports.Baskets baskets;

    @Autowired
    CheckoutApiFixture.Ports.Crm customers;

    @Autowired
    JdbcTemplate jdbc;

    MockMvc mvc;

    @BeforeEach
    void aRouteChainOverAnUnrefusedFarSide() {
        mvc = routesOf(context);
        farSide.forget();
    }

    /**
     * The class dirtying the fakes cleans up after itself: {@link CheckoutRestartTest} shares this cached context but holds no
     * reference to the offers or the policy it moves here (the second class used to fail in the same Gradle invocation, §Known gaps).
     */
    @AfterEach
    void leavesNoFakeDirtied() {
        farSide.forget();
    }

    @Test
    void createsTheOrderAndAnswersTheConfirmationPage() throws Exception {
        checkouts.save(CheckoutProcessFixture.aFilledCheckout());

        MockHttpServletResponse response = confirm();

        assertThat(response.getStatus()).isEqualTo(201);
        String orderHash = (String) HttpFixture.json(response, "$.order.orderHash");
        assertThat(orderHash).matches("sha256:[0-9a-f]{64}");
        JsonAssert.assertThat(HttpFixture.body(response)).isExactlyLike("""
                {
                  "basketId": "B-7f3a",
                  "checkoutId": "CO-3f7a91c4",
                  "state": "ordered",
                  "order": {
                    "orderHash": "%s",
                    "placedAt": "2026-11-26T10:00:00Z",
                    "fulfilment": { "processingId": "OP-2026-0002", "state": "pending", "duplicate": false }
                  }
                }
                """.formatted(orderHash));
        assertThat(theRow()).containsEntry("state", "ordered")
                .containsEntry("order_hash", orderHash)
                .containsEntry("paid_total", 114880L)
                .containsEntry("processing_id", PROCESSING_ID)
                .containsEntry("fulfilment_state", "pending");
        assertThat(baskets.archived()).singleElement()
                .satisfies(archived -> assertThat(archived.checkoutId()).isEqualTo(CheckoutProcessFixture.CHECKOUT_ID));
        assertThat(lastRecipients.recipientOf(CUSTOMER_ID)).contains(CheckoutProcessFixture.aRecipient());
        assertThat(customers.orders()).singleElement().satisfies(reported -> {
            assertThat(reported.orderHash()).isEqualTo(orderHash);
            assertThat(reported.total().amount()).isEqualTo(114880);
            assertThat(reported.lines()).singleElement()
                    .satisfies(line -> assertThat(line.productNumber()).isEqualTo(FIRST_OFFER));
        });
        assertThat(payments.requests()).singleElement()
                .satisfies(request -> assertThat(request.amount()).isEqualTo(114880));
    }

    @Test
    void answersTheReplayWith200AndNeverASecondOrder() throws Exception {
        checkouts.save(CheckoutProcessFixture.aFilledCheckout());
        String first = HttpFixture.body(confirm());

        MockHttpServletResponse replay = confirm();

        assertThat(replay.getStatus()).isEqualTo(200);
        JsonAssert.assertThat(HttpFixture.body(replay)).isExactlyLike(
                first.replace("\"duplicate\":false", "\"duplicate\":true"));
        assertThat(fulfilment.handedOver()).hasSize(1);
        assertThat(baskets.archived()).hasSize(1);
    }

    @Test
    void refusesARevisionOlderThanTheHeldOne() throws Exception {
        checkouts.save(CheckoutProcessFixture.aFilledCheckout());

        MockHttpServletResponse response = confirmWith("{ \"revision\": 6 }");

        assertThat(response.getStatus()).isEqualTo(409);
        JsonAssert.assertThat(HttpFixture.body(response)).isExactlyLike("""
                { "error": "HANDOVER_STALE", "revision": 6, "heldRevision": 7 }
                """);
        assertThat(theRow()).containsEntry("state", "open");
    }

    @Test
    void refusesAConfirmationTheGuardCannotAllow() throws Exception {
        checkouts.save(CheckoutProcessFixture.aCheckout());

        MockHttpServletResponse response = confirm();

        assertThat(response.getStatus()).isEqualTo(422);
        JsonAssert.assertThat(HttpFixture.body(response)).isExactlyLike("""
                {
                  "error": "CHECKOUT_NOT_READY",
                  "reasons": ["DELIVERY_NOT_CHOSEN", "RECIPIENT_MISSING"],
                  "missing": ["recipient"]
                }
                """);
        assertThat(payments.requests()).isEmpty();
        assertThat(fulfilment.handedOver()).isEmpty();
    }

    @Test
    void refusesAConfirmationWhoseOfferCouldNotBeRead() throws Exception {
        checkouts.save(CheckoutProcessFixture.aFilledCheckout());
        offers.doesNotAnswer();

        MockHttpServletResponse response = confirm();

        assertThat(response.getStatus()).isEqualTo(422);
        JsonAssert.assertThat(HttpFixture.body(response)).isExactlyLike("""
                { "error": "CHECKOUT_NOT_READY", "reasons": ["OFFER_DETAILS_MISSING"], "missing": [] }
                """);
    }

    @Test
    void refusesAConfirmationWhoseChosenMethodNoLongerCarriesTheContent() throws Exception {
        checkouts.save(CheckoutProcessFixture.aFilledCheckout());
        policies.excludes(CheckoutProcessFixture.COURIER);

        MockHttpServletResponse response = confirm();

        assertThat(response.getStatus()).isEqualTo(422);
        JsonAssert.assertThat(HttpFixture.body(response)).isExactlyLike("""
                { "error": "CHECKOUT_NOT_READY", "reasons": ["DELIVERY_METHOD_NOT_FEASIBLE"], "missing": [] }
                """);
    }

    @Test
    void refusesATotalThatMovedAfterThePageWasRendered() throws Exception {
        checkouts.save(CheckoutProcessFixture.aFilledCheckout());
        offers.sells(FIRST_OFFER, CheckoutApiFixture.MOVED_PRICE);

        MockHttpServletResponse response = confirm();

        assertThat(response.getStatus()).isEqualTo(422);
        JsonAssert.assertThat(HttpFixture.body(response)).isExactlyLike("""
                {
                  "error": "PRICE_CHANGED",
                  "difference": {
                    "productValue": { "direction": "dearer", "amount": { "amount": 2000, "currency": "PLN" } },
                    "delivery": { "direction": "same", "amount": { "amount": 0, "currency": "PLN" } },
                    "totalWithDelivery": { "direction": "dearer", "amount": { "amount": 2000, "currency": "PLN" } }
                  }
                }
                """);
        assertThat(theRow()).containsEntry("state", "open").containsEntry("paid_total", null);
    }

    @Test
    void clearsTheRefusalWithTheNextHandoverTheBasketComposes() throws Exception {
        checkouts.save(CheckoutProcessFixture.aFilledCheckout());
        offers.sells(FIRST_OFFER, CheckoutApiFixture.MOVED_PRICE);
        assertThat(confirm().getStatus()).isEqualTo(422);

        CheckoutProcessEditor held = checkouts.get(BASKET_ID).orElseThrow();
        held.reprice(CheckoutApiFixture.aHandoverAt(8, CheckoutApiFixture.MOVED_PRICE), true);
        checkouts.save(held);

        assertThat(confirmWith("{ \"revision\": 8 }").getStatus()).isEqualTo(201);
    }

    @Test
    void refusesAConfirmationOfAnotherAmount() throws Exception {
        checkouts.save(CheckoutProcessFixture.aFilledCheckout());
        payments.answersAnotherAmount();

        MockHttpServletResponse response = confirm();

        assertThat(response.getStatus()).isEqualTo(422);
        JsonAssert.assertThat(HttpFixture.body(response)).isExactlyLike("""
                {
                  "error": "PAYMENT_AMOUNT_MISMATCH",
                  "confirmed": { "amount": 116880, "currency": "PLN", "kind": "charge" },
                  "total": { "amount": 114880, "currency": "PLN", "kind": "charge" }
                }
                """);
        assertThat(theRow()).containsEntry("state", "open");
    }

    @Test
    void refusesADeclinedPayment() throws Exception {
        checkouts.save(CheckoutProcessFixture.aFilledCheckout());
        payments.declines();

        MockHttpServletResponse response = confirm();

        assertThat(response.getStatus()).isEqualTo(422);
        JsonAssert.assertThat(HttpFixture.body(response)).isExactlyLike("""
                { "error": "PAYMENT_DECLINED" }
                """);
        assertThat(fulfilment.handedOver()).isEmpty();
    }

    @Test
    void refusesAConfirmationThatDidNotAnswer() throws Exception {
        checkouts.save(CheckoutProcessFixture.aFilledCheckout());
        payments.doesNotAnswer();

        MockHttpServletResponse response = confirm();

        assertThat(response.getStatus()).isEqualTo(503);
        JsonAssert.assertThat(HttpFixture.body(response)).isExactlyLike("""
                { "error": "PAYMENT_UNAVAILABLE" }
                """);
        assertThat(theRow()).containsEntry("state", "open").containsEntry("order_body", null);
    }

    @Test
    void keepsTheFrozenOrderWhenFulfilmentDoesNotAnswerAndResendsItOnTheRetry() throws Exception {
        checkouts.save(CheckoutProcessFixture.aFilledCheckout());
        fulfilment.doesNotAnswer();

        MockHttpServletResponse unavailable = confirm();

        assertThat(unavailable.getStatus()).isEqualTo(503);
        JsonAssert.assertThat(HttpFixture.body(unavailable)).isExactlyLike("""
                { "error": "FULFILMENT_UNAVAILABLE" }
                """);
        assertThat(theRow()).containsEntry("state", "confirmed").containsKeys("order_hash", "order_body", "placed_at",
                "paid_total");
        fulfilment.creates();

        assertThat(confirm().getStatus()).isEqualTo(201);
        List<Order> resent = fulfilment.handedOver();
        assertThat(resent).hasSize(2);
        assertThat(resent).extracting(Order::orderHash).containsOnly(resent.getFirst().orderHash());
        assertThat(theRow()).containsEntry("state", "ordered");
    }

    @Test
    void answersTheRetryOfAnUnansweredCallWithTheStatusFulfilmentStates() throws Exception {
        checkouts.save(CheckoutProcessFixture.aFilledCheckout());
        fulfilment.doesNotAnswer();
        assertThat(confirm().getStatus()).isEqualTo(503);

        fulfilment.replays();

        MockHttpServletResponse retried = confirm();
        assertThat(retried.getStatus()).isEqualTo(200);
        JsonAssert.assertThat(HttpFixture.body(retried)).hasFieldsLike("""
                {
                  "state": "ordered",
                  "order": {
                    "fulfilment": { "processingId": "OP-2026-0002", "state": "pending", "duplicate": true }
                  }
                }
                """);
    }

    @Test
    void releasesTheCheckoutWhenFulfilmentRefusesTheOrder() throws Exception {
        checkouts.save(CheckoutProcessFixture.aFilledCheckout());
        fulfilment.refuses();

        MockHttpServletResponse response = confirm();

        assertThat(response.getStatus()).isEqualTo(502);
        JsonAssert.assertThat(HttpFixture.body(response)).isExactlyLike("""
                { "error": "FULFILMENT_REFUSED", "code": "ORDER_INCOMPLETE", "missing": ["lines.name"] }
                """);
        assertThat(theRow()).containsEntry("state", "open").containsEntry("order_hash", null)
                .containsEntry("order_body", null).containsEntry("placed_at", null).containsEntry("paid_total", null);
        assertThat(theRow().get("recipient")).isNotNull();
        assertThat(theRow().get("delivery")).isNotNull();
    }

    @Test
    void refusesAConfirmationThatNamesNoRevision() throws Exception {
        checkouts.save(CheckoutProcessFixture.aFilledCheckout());

        MockHttpServletResponse response = confirmWith("{}");

        assertThat(response.getStatus()).isEqualTo(400);
        JsonAssert.assertThat(HttpFixture.body(response)).isExactlyLike("""
                { "errors": [ { "field": "revision", "message": "a confirmation states the revision the page was rendered from" } ] }
                """);
    }

    private MockHttpServletResponse confirm() throws Exception {
        return confirmWith(CONFIRMATION);
    }

    private MockHttpServletResponse confirmWith(String body) throws Exception {
        return CheckoutApiFixture.asCustomer(mvc, post("/checkouts/{basketId}/confirmation", BASKET_ID)
                .contentType(APPLICATION_JSON).content(body));
    }

    private Map<String, Object> theRow() {
        return jdbc.queryForMap("""
                select state, order_hash, order_body, placed_at, paid_total, processing_id, fulfilment_state,
                       recipient::text as recipient, delivery::text as delivery
                from checkout_process where basket_id = ?""", BASKET_ID);
    }
}
