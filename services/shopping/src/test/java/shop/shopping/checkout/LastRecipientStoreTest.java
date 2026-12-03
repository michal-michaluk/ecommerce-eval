package shop.shopping.checkout;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import shop.shopping.IntegrationTest;
import shop.shopping.handover.HandoverFixture;

import static org.assertj.core.api.Assertions.assertThat;
import static shop.shopping.checkout.CheckoutProcessFixture.aRecipient;
import static shop.shopping.checkout.CheckoutProcessFixture.anInvoicedRecipient;

/**
 * The last-used-recipient store (element 05 RULE-1, D42): the recipient of the previous order, keyed by the customer, so the next
 * checkout's form opens prefilled without a CRM read — one row per customer, upserted, and nothing at all for a customer who never
 * ordered.
 */
@IntegrationTest
class LastRecipientStoreTest {

    @Autowired
    LastRecipientStore recipients;

    @Autowired
    JdbcTemplate jdbc;

    @PersistenceContext
    EntityManager entityManager;

    @Test
    void remembersTheRecipientOfTheCustomer() {
        recipients.remember(HandoverFixture.CUSTOMER_ID, aRecipient());

        assertThat(recipients.recipientOf(HandoverFixture.CUSTOMER_ID)).contains(aRecipient());
    }

    @Test
    void upsertsOneRowPerCustomerWithTheLatestRecipient() {
        recipients.remember(HandoverFixture.CUSTOMER_ID, aRecipient());

        recipients.remember(HandoverFixture.CUSTOMER_ID, anInvoicedRecipient());
        entityManager.flush();

        assertThat(recipients.recipientOf(HandoverFixture.CUSTOMER_ID)).contains(anInvoicedRecipient());
        assertThat(countOf(HandoverFixture.CUSTOMER_ID)).isEqualTo(1);
    }

    @Test
    void answersNoRecipientForACustomerWhoNeverOrdered() {
        assertThat(recipients.recipientOf("C-nobody")).isEmpty();
    }

    private int countOf(String customerId) {
        return jdbc.queryForObject("select count(*) from last_recipient where customer_id = ?", Integer.class,
                customerId);
    }
}
