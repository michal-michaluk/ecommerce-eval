package shop.shopping.checkout;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.Map;
import java.util.Optional;

import shop.shopping.IntegrationTest;
import shop.shopping.handover.CheckoutHandover;
import shop.shopping.handover.CheckoutHandovers;
import shop.shopping.handover.Handover;
import shop.shopping.error.ShoppingException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static shop.shopping.checkout.CheckoutProcessFixture.CHECKOUT_ID;
import static shop.shopping.checkout.CheckoutProcessFixture.aFilledCheckout;
import static shop.shopping.checkout.CheckoutProcessFixture.aFrozenCheckout;
import static shop.shopping.checkout.CheckoutProcessFixture.anOrderedCheckout;
import static shop.shopping.checkout.CheckoutServiceFixture.receiverOver;
import static shop.shopping.checkout.CheckoutServiceFixture.receiverWithoutTheCourier;
import static shop.shopping.handover.HandoverFixture.BASKET_ID;
import static shop.shopping.handover.HandoverFixture.aHandover;
import static shop.shopping.handover.HandoverFixture.aHandoverOf;
import static shop.shopping.handover.HandoverFixture.aHandoverOfOtherContent;

@IntegrationTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class CheckoutServiceTest {

    @Autowired
    CheckoutProcessRepository checkouts;

    @Autowired
    CheckoutHandovers receiver;

    @Autowired
    PlatformTransactionManager transactions;

    @Autowired
    JdbcTemplate jdbc;

    CheckoutService checkout;

    @BeforeEach
    void aReceiverOverNoStoredCheckout() {
        forgetTheCheckouts();
        checkout = receiverOver(checkouts, new FixtureDeliveryMethodsPolicy(Map.of()));
    }

    @AfterEach
    void leavesNoStoredCheckoutBehind() {
        forgetTheCheckouts();
    }

    @Test
    void opensOneCheckoutHoldingTheAcceptedHandover() {
        Handover handover = aHandover(5);

        CheckoutHandover accepted = checkout.accept(handover);

        assertThat(accepted.handoverId()).isEqualTo(handover.handoverId());
        assertThat(accepted.revision()).isEqualTo(5);
        assertThat(accepted.checkoutId()).matches("CO-[0-9a-f]{8}");
        Map<String, Object> row = theRowOf(BASKET_ID);
        assertThat(row).containsEntry("state", "open")
                .containsEntry("revision", 5L)
                .containsEntry("content_digest", handover.contentDigest())
                .containsEntry("checkout_id", accepted.checkoutId());
        assertThat((String) row.get("handover")).contains(handover.contentDigest());
        assertThat(rows()).isEqualTo(1);
    }

    @Test
    void answersTheHeldReceiptForTheSameDigestAndWritesNothing() {
        CheckoutHandover first = checkout.accept(aHandover(5));
        Map<String, Object> held = theRowOf(BASKET_ID);

        CheckoutHandover replay = checkout.accept(aHandover(5));

        assertThat(replay).isEqualTo(first);
        assertThat(theRowOf(BASKET_ID)).isEqualTo(held);
        assertThat(rows()).isEqualTo(1);
    }

    @Test
    void refusesAnOlderRevisionAndLeavesTheRowByteIdentical() {
        checkout.accept(aHandover(5));
        Map<String, Object> held = theRowOf(BASKET_ID);

        assertThatThrownBy(() -> checkout.accept(aHandoverOfOtherContent(4)))
                .isInstanceOfSatisfying(ShoppingException.class, refused -> {
                    assertThat(refused.error()).isEqualTo(ShoppingException.Error.HANDOVER_STALE);
                    assertThat(refused.details()).containsExactly(BASKET_ID, 4L, 5L);
                });

        assertThat(theRowOf(BASKET_ID)).isEqualTo(held);
    }

    @Test
    void keepsTheRowItWroteWhenTheCallersTransactionRollsBack() {
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            receiver.accept(aHandover(5));
            status.setRollbackOnly();
        });

        assertThat(rows()).isEqualTo(1);
    }

    @Test
    void answersTheSameCheckoutFromASecondReceiver() {
        CheckoutHandover accepted = checkout.accept(aHandover(5));

        CheckoutHandover replayed = receiverOver(checkouts, new FixtureDeliveryMethodsPolicy(Map.of())).accept(aHandover(5));

        assertThat(replayed).isEqualTo(accepted);
    }

    @Test
    void acceptsANewerHandoverAndKeepsTheCheckoutIdentity() {
        CheckoutHandover first = checkout.accept(aHandover(5));
        Handover newer = aHandoverOfOtherContent(6);

        CheckoutHandover replaced = checkout.accept(newer);

        assertThat(replaced.revision()).isEqualTo(6);
        assertThat(replaced.checkoutId()).isEqualTo(first.checkoutId());
        assertThat(theRowOf(BASKET_ID)).containsEntry("state", "open")
                .containsEntry("revision", 6L)
                .containsEntry("content_digest", newer.contentDigest())
                .containsEntry("checkout_id", first.checkoutId());
    }

    @Test
    void acceptsAnotherDigestAtTheHeldRevisionRatherThanAnsweringTheOldReceipt() {
        CheckoutHandover earlier = checkout.accept(aHandover(5));
        Handover changed = aHandoverOfOtherContent(5);

        CheckoutHandover accepted = checkout.accept(changed);

        assertThat(accepted.revision()).isEqualTo(5);
        assertThat(accepted.checkoutId()).isEqualTo(earlier.checkoutId());
        assertThat(theRowOf(BASKET_ID)).containsEntry("content_digest", changed.contentDigest());
    }

    @Test
    void answersTheWinnersReceiptWhenTwoAcceptsRaceToInsertTheSameBasket() {
        checkouts.save(CheckoutProcessEditor.open(aHandover(5), CHECKOUT_ID));

        CheckoutHandover answered = receiverOver(new ReadBeforeTheWinnerCommitted(checkouts),
                new FixtureDeliveryMethodsPolicy(Map.of())).accept(aHandover(5));

        assertThat(answered.checkoutId()).isEqualTo(CHECKOUT_ID);
        assertThat(rows()).isEqualTo(1);
    }

    @Test
    void holdsOneCheckoutPerBasketNotOneForTheWholeSlice() {
        CheckoutHandover first = checkout.accept(aHandoverOf(BASKET_ID, 5));

        CheckoutHandover otherBasket = checkout.accept(aHandoverOf("B-another", 1));

        assertThat(otherBasket.checkoutId()).isNotEqualTo(first.checkoutId());
        assertThat(theRowOf("B-another")).containsEntry("revision", 1L);
    }

    @Test
    void refusesAHandoverForAConfirmedCheckoutAndLeavesTheFreezeUntouched() {
        checkouts.save(aFrozenCheckout());
        Map<String, Object> frozen = theRowOf(BASKET_ID);

        assertThatThrownBy(() -> checkout.accept(aHandoverOfOtherContent(9)))
                .isInstanceOfSatisfying(ShoppingException.class, refused -> {
                    assertThat(refused.error()).isEqualTo(ShoppingException.Error.CHECKOUT_FROZEN);
                    assertThat(refused.details()).containsExactly(BASKET_ID, CHECKOUT_ID, CheckoutState.confirmed);
                });

        assertThat(theRowOf(BASKET_ID)).isEqualTo(frozen);
    }

    @Test
    void refusesAHandoverForAnOrderedCheckoutAsWell() {
        checkouts.save(anOrderedCheckout());
        Map<String, Object> ordered = theRowOf(BASKET_ID);

        assertThatThrownBy(() -> checkout.accept(aHandover(9)))
                .isInstanceOfSatisfying(ShoppingException.class, refused -> {
                    assertThat(refused.error()).isEqualTo(ShoppingException.Error.CHECKOUT_FROZEN);
                    assertThat(refused.details()).containsExactly(BASKET_ID, CHECKOUT_ID, CheckoutState.ordered);
                });

        assertThat(theRowOf(BASKET_ID)).isEqualTo(ordered);
    }

    @Test
    void refusesAFrozenCheckoutBeforeItWeighsTheRevision() {
        checkouts.save(aFrozenCheckout());

        assertThatThrownBy(() -> checkout.accept(aHandoverOfOtherContent(2)))
                .isInstanceOfSatisfying(ShoppingException.class,
                        refused -> assertThat(refused.error()).isEqualTo(ShoppingException.Error.CHECKOUT_FROZEN));
    }

    @Test
    void answersAReceiptAndNothingElse() {
        assertThat(Arrays.stream(CheckoutHandover.class.getRecordComponents()).map(RecordComponent::getName))
                .containsExactly("handoverId", "revision", "checkoutId");
    }

    @Test
    void clearsTheDeliveryWhenTheNewerHandoversPolicyExcludesTheHeldMethod() {
        checkouts.save(aFilledCheckout());
        Object heldRecipient = theRowOf(BASKET_ID).get("recipient");
        CheckoutService excludingTheCourier = receiverOver(checkouts,
                new FixtureDeliveryMethodsPolicy(Map.of(CheckoutProcessFixture.COURIER, "excluded:CONTENT_NOT_ELIGIBLE")));

        excludingTheCourier.accept(aHandoverOfOtherContent(9));

        assertThat(theRowOf(BASKET_ID)).containsEntry("revision", 9L).containsEntry("recipient", heldRecipient);
        assertThat(theRowOf(BASKET_ID).get("delivery")).isNull();
    }

    @Test
    void keepsTheDeliveryWhenTheNewerContentStillCarriesTheHeldMethod() {
        checkouts.save(aFilledCheckout());
        Map<String, Object> held = theRowOf(BASKET_ID);

        checkout.accept(aHandoverOfOtherContent(9));

        assertThat(theRowOf(BASKET_ID)).containsEntry("revision", 9L)
                .containsEntry("delivery", held.get("delivery"))
                .containsEntry("recipient", held.get("recipient"));
        assertThat(held.get("delivery")).isNotNull();
    }

    @Test
    void clearsADeliveryTheCatalogueNoLongerOffersAndStillKeepsTheRecipient() {
        checkouts.save(aFilledCheckout());
        Object heldRecipient = theRowOf(BASKET_ID).get("recipient");

        receiverWithoutTheCourier(checkouts).accept(aHandoverOfOtherContent(9));

        assertThat(theRowOf(BASKET_ID)).containsEntry("recipient", heldRecipient);
        assertThat(theRowOf(BASKET_ID).get("delivery")).isNull();
    }

    private Map<String, Object> theRowOf(String basketId) {
        return jdbc.queryForMap("""
                select basket_id, state, revision, content_digest, checkout_id, order_hash, placed_at, paid_total,
                       processing_id, fulfilment_state, version, created_at, updated_at,
                       handover::text as handover, delivery::text as delivery, recipient::text as recipient,
                       order_body::text as order_body
                from checkout_process where basket_id = ?""", basketId);
    }

    private int rows() {
        return jdbc.queryForObject("select count(*) from checkout_process", Integer.class);
    }

    private void forgetTheCheckouts() {
        jdbc.update("delete from checkout_process");
    }

    static class ReadBeforeTheWinnerCommitted implements CheckoutProcessRepository {

        private final CheckoutProcessRepository checkouts;

        private int reads;

        private boolean refused;

        ReadBeforeTheWinnerCommitted(CheckoutProcessRepository checkouts) {
            this.checkouts = checkouts;
        }

        @Override
        public Optional<CheckoutProcessEditor> get(String basketId) {
            reads++;
            return reads == 1 ? Optional.empty() : checkouts.get(basketId);
        }

        @Override
        public void save(CheckoutProcessEditor checkout) {
            if (refused) {
                checkouts.save(checkout);
                return;
            }
            refused = true;
            throw new DataIntegrityViolationException(
                    "duplicate key value violates unique constraint \"checkout_process_pkey\"");
        }
    }
}
