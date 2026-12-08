package shop.shopping.basket;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import shop.shopping.customer.CustomerId;
import shop.shopping.error.ShoppingException;

@Repository
class DocumentBasketRepository implements BasketRepository {

    private static final String ACTIVE_BASKET_INDEX = "basket_active_customer_idx";

    private final BasketRows baskets;
    private final ApplicationEventPublisher publisher;

    DocumentBasketRepository(BasketRows baskets, ApplicationEventPublisher publisher) {
        this.baskets = baskets;
        this.publisher = publisher;
    }

    @Override
    public Optional<BasketEditor> get(String basketId) {
        return baskets.findById(basketId).map(DocumentBasketRepository::rehydrate);
    }

    @Override
    public Optional<BasketEditor> findActiveFor(CustomerId customerId) {
        return baskets.findByCustomerIdAndActive(customerId.value(), true).map(DocumentBasketRepository::rehydrate);
    }

    @Override
    @Transactional
    public void save(BasketEditor basket) {
        List<DomainEvent> emitted = eventsEmittedFrom(basket);
        Basket snapshot = basket.toSnapshot();
        if (write(snapshot)) {
            publisher.publishEvent(snapshot);
        }
        emitted.forEach(publisher::publishEvent);
    }

    static List<DomainEvent> eventsEmittedFrom(BasketEditor basket) {
        List<DomainEvent> emitted = List.copyOf(basket.events);
        basket.events.clear();
        return emitted;
    }

    private static BasketEditor rehydrate(BasketEntity entity) {
        Basket snapshot = entity.snapshot();
        return new BasketEditor(snapshot.basketId(), new ArrayList<>(), snapshot.customerId(), snapshot.currency(),
                new ArrayList<>(snapshot.items()), snapshot.state(), snapshot.revision(), snapshot.lastHandover());
    }

    private boolean write(Basket snapshot) {
        Optional<BasketEntity> stored = baskets.findById(snapshot.basketId().value());
        boolean changed = stored.map(row -> !snapshot.saysTheSameAs(row.snapshot())).orElse(true);
        try {
            baskets.saveAndFlush(stored.orElseGet(() -> new BasketEntity(snapshot)).setSnapshot(snapshot));
        } catch (OptimisticLockingFailureException lost) {
            throw concurrentModification(snapshot, lost);
        } catch (DataIntegrityViolationException refused) {
            throw isSecondActiveBasket(refused) ? concurrentModification(snapshot, refused) : refused;
        }
        return changed;
    }

    private static ShoppingException concurrentModification(Basket snapshot, RuntimeException cause) {
        return new ShoppingException(ShoppingException.Error.CONCURRENT_MODIFICATION, cause,
                snapshot.basketId().value());
    }

    private static boolean isSecondActiveBasket(Throwable failure) {
        return causesOf(failure).stream()
                .filter(SQLException.class::isInstance)
                .map(SQLException.class::cast)
                .anyMatch(refused -> refused.getMessage() != null
                        && refused.getMessage().contains(ACTIVE_BASKET_INDEX));
    }

    private static List<Throwable> causesOf(Throwable failure) {
        List<Throwable> causes = new ArrayList<>();
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            causes.add(cause);
        }
        return causes;
    }

    interface BasketRows extends JpaRepository<BasketEntity, String> {

        Optional<BasketEntity> findByCustomerIdAndActive(String customerId, boolean active);
    }

    @Entity
    @Table(name = "basket")
    static class BasketEntity {

        @Id
        @Column(name = "basket_id")
        private String basketId;
        @Version
        private long version;
        @Column(name = "customer_id")
        private String customerId;
        @Column(name = "active")
        private boolean active;
        @JdbcTypeCode(SqlTypes.JSON)
        private Basket snapshot;

        protected BasketEntity() {
        }

        BasketEntity(Basket snapshot) {
            this.basketId = snapshot.basketId().value();
            setSnapshot(snapshot);
        }

        Basket snapshot() {
            return snapshot;
        }

        BasketEntity setSnapshot(Basket snapshot) {
            this.snapshot = snapshot;
            this.customerId = snapshot.customerId().value();
            this.active = snapshot.isActive();
            return this;
        }
    }
}
