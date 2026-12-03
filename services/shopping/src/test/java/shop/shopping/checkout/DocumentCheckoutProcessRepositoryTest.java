package shop.shopping.checkout;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Map;

import shop.shopping.IntegrationTest;
import shop.shopping.handover.HandoverFixture;
import shop.shopping.error.ShoppingException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static shop.shopping.checkout.CheckoutProcessFixture.CHECKOUT_ID;
import static shop.shopping.checkout.CheckoutProcessFixture.ORDER_HASH;
import static shop.shopping.checkout.CheckoutProcessFixture.PROCESSING_ID;
import static shop.shopping.checkout.CheckoutProcessFixture.aFilledCheckout;
import static shop.shopping.checkout.CheckoutProcessFixture.aFrozenCheckout;
import static shop.shopping.checkout.CheckoutProcessFixture.aPaidTotal;
import static shop.shopping.checkout.CheckoutProcessFixture.aRecipient;
import static shop.shopping.checkout.CheckoutProcessFixture.anInvoicedRecipient;
import static shop.shopping.checkout.CheckoutProcessFixture.anOrderedCheckout;

/**
 * The checkout's document adapter: one JSONB row per basket, with the aggregate round-tripping through its snapshot, the frozen
 * order stored as the document it is (element 15 §Change list), a restart reading the same row instead of minting a second
 * {@code checkoutId} (T4) and a lost update refused instead of silently applied (RULE-13, basket D62).
 */
@IntegrationTest
class DocumentCheckoutProcessRepositoryTest {

    @Autowired
    CheckoutProcessRepository checkouts;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    PlatformTransactionManager transactionManager;

    @PersistenceContext
    EntityManager entityManager;

    @Test
    void storesTheCheckoutAndReadsItBackWithItsHandover() {
        CheckoutProcess frozen = aFrozenCheckout().toSnapshot();

        checkouts.save(aFrozenCheckout());

        assertThat(checkouts.get(HandoverFixture.BASKET_ID)).get()
                .satisfies(found -> assertThat(found.toSnapshot()).isEqualTo(frozen));
    }

    @Test
    void keepsTheRowsTheContractReadsAsColumnsAndTheOrderAsADocument() {
        checkouts.save(anOrderedCheckout());

        Map<String, Object> row = jdbc.queryForMap("""
                select state, revision, order_hash, paid_total, fulfilment_state,
                       order_body ->> 'orderHash' as body_hash
                from checkout_process where basket_id = ?""", HandoverFixture.BASKET_ID);

        assertThat(row).containsEntry("state", "ordered")
                .containsEntry("revision", 7L)
                .containsEntry("order_hash", ORDER_HASH)
                .containsEntry("paid_total", aPaidTotal().amount())
                .containsEntry("fulfilment_state", "pending")
                .containsEntry("body_hash", ORDER_HASH);
    }

    @Test
    void readsTheSameRowAfterARestartInsteadOfMintingASecondCheckout() {
        checkouts.save(anOrderedCheckout());
        entityManager.flush();
        entityManager.clear();

        CheckoutProcess reread = checkouts.get(HandoverFixture.BASKET_ID).orElseThrow().toSnapshot();

        assertThat(reread.checkoutId()).isEqualTo(CHECKOUT_ID);
        assertThat(reread.state()).isEqualTo(CheckoutState.ordered);
        assertThat(reread.processingId()).isEqualTo(PROCESSING_ID);
        assertThat(reread.paidTotal()).isEqualTo(aPaidTotal());
        assertThat(reread.recipient()).isEqualTo(aRecipient());
    }

    @Test
    void answersNoCheckoutForABasketThatWasNeverHandedOver() {
        assertThat(checkouts.get("B-not-handed-over")).isEmpty();
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void refusesAWriteThatLostTheRace() {
        checkouts.save(aFilledCheckout());

        assertThatThrownBy(this::writtenAfterAnotherWriteLanded)
                .isInstanceOfSatisfying(ShoppingException.class, refused -> assertThat(refused.error())
                        .isEqualTo(ShoppingException.Error.CONCURRENT_MODIFICATION));
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void keepsTheWinnersRecipientWhenAWriteLostTheRace() {
        checkouts.save(aFilledCheckout());

        assertThatThrownBy(this::writtenAfterAnotherWriteLanded).isInstanceOf(ShoppingException.class);

        assertThat(checkouts.get(HandoverFixture.BASKET_ID).orElseThrow().toSnapshot().recipient())
                .isEqualTo(anInvoicedRecipient());
    }

    private void writtenAfterAnotherWriteLanded() {
        TransactionTemplate held = new TransactionTemplate(transactionManager);
        held.executeWithoutResult(status -> {
            CheckoutProcessEditor loaded = checkouts.get(HandoverFixture.BASKET_ID).orElseThrow();
            writtenWhileHeld();
            checkouts.save(loaded);
        });
    }

    private void writtenWhileHeld() {
        TransactionTemplate committing = new TransactionTemplate(transactionManager);
        committing.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        committing.executeWithoutResult(status -> {
            CheckoutProcessEditor winner = checkouts.get(HandoverFixture.BASKET_ID).orElseThrow();
            winner.saveRecipient(anInvoicedRecipient());
            checkouts.save(winner);
        });
    }
}
