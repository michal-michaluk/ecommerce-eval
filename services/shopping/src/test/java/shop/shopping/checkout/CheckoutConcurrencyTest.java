package shop.shopping.checkout;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import shop.shopping.FixedClockFixture;
import shop.shopping.IntegrationTest;
import shop.shopping.kernel.ShoppingException;

import static org.assertj.core.api.Assertions.assertThat;
import static shop.shopping.checkout.CheckoutApiFixture.BASKET_ID;
import static shop.shopping.checkout.CheckoutApiFixture.CUSTOMER_ID;

/**
 * DoD34: two confirmations of one checkout, in flight together, leave exactly one order.
 *
 * <p>The state set cannot be the gate — {@code confirmed} is what a retry of an unanswered fulfilment reads, so a second caller may
 * legitimately find it (element 11 §4 "Why {@code confirmed} is a retry and not a {@code 409}"). The row's {@code @Version} is:
 * the attempt that loses the write answers {@code 409 CONCURRENT_MODIFICATION} and writes nothing, and an attempt that arrives after
 * the winner committed finds {@code ordered} and answers the stored order with {@code duplicate: true} (basket D62, RULE-13). Both
 * halves are accepted here, because which one happens is scheduling; what is not accepted is a second order.
 *
 * <p>Nothing runs in the test's transaction: each attempt must commit its own, or no version would ever conflict.
 */
@IntegrationTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import({FixedClockFixture.class, CheckoutApiFixture.Ports.class})
class CheckoutConcurrencyTest {

    @Autowired
    CheckoutProcessService checkouts;

    @Autowired
    CheckoutProcessRepository stored;

    @Autowired
    CheckoutApiFixture.Ports.Fulfilment fulfilment;

    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void oneOpenCheckoutAndAnAcceptingFulfilment() {
        fulfilment.forget();
        forgetEverything();
        stored.save(CheckoutProcessFixture.aFilledCheckout());
    }

    /**
     * Both tables this class commits into. Nothing runs in the test's transaction here, so the order it places leaves a
     * {@code last_recipient} row behind — which is what the next visit prefills from (element 05 RULE-1) — and a class reading a
     * checkout that holds no recipient would otherwise answer it.
     */
    @AfterEach
    void leavesNoCheckoutBehind() {
        forgetEverything();
    }

    private void forgetEverything() {
        jdbc.update("delete from checkout_process");
        jdbc.update("delete from last_recipient");
    }

    @Test
    void letsExactlyOneOfTwoConfirmationsCreateTheOrder() throws Exception {
        List<String> answers = twoConfirmationsInFlight();

        assertThat(answers).filteredOn("ACCEPTED created"::equals).hasSize(1);
        assertThat(answers).filteredOn(answer -> !answer.equals("ACCEPTED created"))
                .allMatch(answer -> answer.equals("CONCURRENT_MODIFICATION") || answer.equals("ACCEPTED replay"));
        assertThat(fulfilment.handedOver()).hasSize(1);
        assertThat(jdbc.queryForObject("select state from checkout_process where basket_id = ?", String.class, BASKET_ID))
                .isEqualTo("ordered");
    }

    private List<String> twoConfirmationsInFlight() throws Exception {
        ExecutorService threads = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<String>> attempts = new ArrayList<>();
            attempts.add(threads.submit(() -> attempt(start)));
            attempts.add(threads.submit(() -> attempt(start)));
            start.countDown();
            List<String> answers = new ArrayList<>();
            for (Future<String> attempt : attempts) {
                answers.add(attempt.get(30, TimeUnit.SECONDS));
            }
            return answers;
        } finally {
            threads.shutdownNow();
        }
    }

    private String attempt(CountDownLatch start) throws InterruptedException {
        start.await();
        try {
            return checkouts.confirm(BASKET_ID, CUSTOMER_ID, 7) instanceof ConfirmationOutcome.Accepted accepted
                    ? (accepted.created() ? "ACCEPTED created" : "ACCEPTED replay")
                    : "NOT ACCEPTED";
        } catch (ShoppingException refused) {
            return refused.error().name();
        }
    }
}
