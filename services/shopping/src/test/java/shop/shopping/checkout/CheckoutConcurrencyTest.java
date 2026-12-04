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
import shop.shopping.error.ShoppingException;

import static org.assertj.core.api.Assertions.assertThat;
import static shop.shopping.checkout.CheckoutApiFixture.BASKET_ID;
import static shop.shopping.checkout.CheckoutApiFixture.CUSTOMER_ID;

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
