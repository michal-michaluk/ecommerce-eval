package shop.shopping.checkout;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

import shop.shopping.customer.Recipient;

/**
 * The {@link LastRecipientStore} document adapter, named the way the basket's own document adapter is: the strategy first, the
 * concept, the repository role ({@code code-structure.md} §Stereotypes) — the suffix is what the shared classifier reads, so a
 * store without it would be an adapter nobody's rule can see.
 *
 * <p>One JSONB row per customer holding the recipient of the order they last placed, so the next visit's form opens prefilled
 * without a CRM read (D14, element 05 RULE-1). The write is an upsert on the customer's own key — the {@code ordered} transition
 * writes it in its transaction (D42) and the retry of that transition writes none a second time. It carries no version: two orders
 * of one customer are two sequential writes, and the later one is the recipient the customer last used, which is the fact the
 * store exists for.
 */
@Repository
class DocumentLastRecipientRepository implements LastRecipientStore {

    private final RecipientRows recipients;
    private final Clock clock;

    DocumentLastRecipientRepository(RecipientRows recipients, Clock clock) {
        this.recipients = recipients;
        this.clock = clock;
    }

    @Override
    public Optional<Recipient> recipientOf(String customerId) {
        return recipients.findById(customerId).map(LastRecipientEntity::recipient);
    }

    @Override
    public void remember(String customerId, Recipient recipient) {
        recipients.save(new LastRecipientEntity(customerId, recipient, Instant.now(clock)));
    }

    interface RecipientRows extends JpaRepository<LastRecipientEntity, String> {
    }

    @Entity
    @Table(name = "last_recipient")
    static class LastRecipientEntity {

        @Id
        @Column(name = "customer_id")
        private String customerId;
        @JdbcTypeCode(SqlTypes.JSON)
        private Recipient recipient;
        @Column(name = "updated_at")
        private Instant updatedAt;

        protected LastRecipientEntity() {
        }

        LastRecipientEntity(String customerId, Recipient recipient, Instant updatedAt) {
            this.customerId = customerId;
            this.recipient = recipient;
            this.updatedAt = updatedAt;
        }

        Recipient recipient() {
            return recipient;
        }
    }
}
