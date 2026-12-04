package shop.shopping.checkout;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.JsonNode;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

import shop.shopping.customer.Recipient;
import shop.shopping.delivery.DeliveryChoice;
import shop.shopping.handover.Handover;
import shop.shopping.money.Money;
import shop.shopping.error.ShoppingException;
import shop.shopping.tools.JsonConfiguration;

@Repository
class DocumentCheckoutProcessRepository implements CheckoutProcessRepository {

    private final CheckoutRows rows;
    private final Clock clock;

    DocumentCheckoutProcessRepository(CheckoutRows rows, Clock clock) {
        this.rows = rows;
        this.clock = clock;
    }

    @Override
    public Optional<CheckoutProcessEditor> get(String basketId) {
        return rows.findById(basketId).map(DocumentCheckoutProcessRepository::rehydrate);
    }

    @Override
    public void save(CheckoutProcessEditor checkout) {
        write(checkout.toSnapshot());
    }

    private static CheckoutProcessEditor rehydrate(CheckoutProcessEntity entity) {
        return CheckoutProcessEditor.restore(entity.snapshot());
    }

    private void write(CheckoutProcess snapshot) {
        Instant writtenAt = Instant.now(clock);
        try {
            rows.saveAndFlush(stored(snapshot, writtenAt));
        } catch (OptimisticLockingFailureException lost) {
            throw new ShoppingException(ShoppingException.Error.CONCURRENT_MODIFICATION, lost, snapshot.basketId());
        }
    }

    private CheckoutProcessEntity stored(CheckoutProcess snapshot, Instant writtenAt) {
        return rows.findById(snapshot.basketId())
                .orElseGet(() -> new CheckoutProcessEntity(snapshot, writtenAt))
                .setSnapshot(snapshot, writtenAt);
    }

    interface CheckoutRows extends JpaRepository<CheckoutProcessEntity, String> {
    }

    @Entity
    @Table(name = "checkout_process")
    static class CheckoutProcessEntity {

        @Id
        @Column(name = "basket_id")
        private String basketId;
        @Column(name = "checkout_id")
        private String checkoutId;
        @Enumerated(EnumType.STRING)
        private CheckoutState state;
        private long revision;
        @Column(name = "content_digest")
        private String contentDigest;
        @JdbcTypeCode(SqlTypes.JSON)
        private Handover handover;
        @JdbcTypeCode(SqlTypes.JSON)
        private DeliveryChoice delivery;
        @JdbcTypeCode(SqlTypes.JSON)
        private Recipient recipient;
        @JdbcTypeCode(SqlTypes.JSON)
        @Column(name = "order_body")
        private JsonNode orderBody;
        @Column(name = "order_hash")
        private String orderHash;
        @Column(name = "placed_at")
        private Instant placedAt;
        @Column(name = "paid_total")
        private Long paidTotal;
        @Column(name = "processing_id")
        private String processingId;
        @Column(name = "fulfilment_state")
        private String fulfilmentState;
        @Column(name = "created_at")
        private Instant createdAt;
        @Column(name = "updated_at")
        private Instant updatedAt;
        @Version
        private long version;

        protected CheckoutProcessEntity() {
        }

        CheckoutProcessEntity(CheckoutProcess snapshot, Instant writtenAt) {
            this.basketId = snapshot.basketId();
            this.createdAt = writtenAt;
            setSnapshot(snapshot, writtenAt);
        }

        CheckoutProcess snapshot() {
            return new CheckoutProcess(checkoutId, handover, state, revision, contentDigest, delivery, recipient,
                    orderBodyOf(orderBody), orderHash, placedAt, paidTotalOf(handover.currency()), processingId,
                    fulfilmentState);
        }

        CheckoutProcessEntity setSnapshot(CheckoutProcess snapshot, Instant writtenAt) {
            this.checkoutId = snapshot.checkoutId();
            this.state = snapshot.state();
            this.revision = snapshot.revision();
            this.contentDigest = snapshot.contentDigest();
            this.handover = snapshot.handover();
            this.delivery = snapshot.delivery();
            this.recipient = snapshot.recipient();
            this.orderBody = storedOrderBodyOf(snapshot.orderBody());
            this.orderHash = snapshot.orderHash();
            this.placedAt = snapshot.placedAt();
            this.paidTotal = snapshot.paidTotal() == null ? null : snapshot.paidTotal().amount();
            this.processingId = snapshot.processingId();
            this.fulfilmentState = snapshot.fulfilmentState();
            this.updatedAt = writtenAt;
            return this;
        }

        private Money paidTotalOf(String currency) {
            return paidTotal == null ? null : new Money(paidTotal, currency);
        }

        private static String orderBodyOf(JsonNode body) {
            return body == null ? null : JsonConfiguration.OBJECT_MAPPER.writeValueAsString(body);
        }

        private static JsonNode storedOrderBodyOf(String body) {
            return body == null ? null : JsonConfiguration.OBJECT_MAPPER.readTree(body);
        }
    }
}
