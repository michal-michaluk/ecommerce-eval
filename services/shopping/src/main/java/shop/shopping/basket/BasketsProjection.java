package shop.shopping.basket;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import shop.shopping.customer.CustomerId;

@Component
@Transactional
class BasketsProjection {

    private final BasketService baskets;
    private final SummaryRows summaries;

    BasketsProjection(BasketService baskets, SummaryRows summaries) {
        this.baskets = baskets;
        this.summaries = summaries;
    }

    List<BasketSummary> summariesOf(CustomerId customerId) {
        recorded(baskets.basketOf(customerId));
        return summaries.findAllByCustomerIdAndActive(customerId.value(), true).stream()
                .map(SummaryEntity::summary)
                .toList();
    }

    void recorded(Basket basket) {
        SummaryEntity row = summaries.findById(basket.basketId().value())
                .orElseGet(() -> new SummaryEntity(basket.basketId().value()));
        if (!row.saysTheSameAs(basket)) {
            summaries.save(row.storedAs(basket));
        }
    }

    interface SummaryRows extends JpaRepository<SummaryEntity, String> {

        List<SummaryEntity> findAllByCustomerIdAndActive(String customerId, boolean active);
    }

    @Entity
    @DynamicUpdate
    @Table(name = "basket_summary")
    static class SummaryEntity {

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
        private BasketSummary summary;

        protected SummaryEntity() {
        }

        SummaryEntity(String basketId) {
            this.basketId = basketId;
        }

        BasketSummary summary() {
            return summary;
        }

        long version() {
            return version;
        }

        boolean saysTheSameAs(Basket basket) {
            return basket.customerId().value().equals(customerId) && active == basket.isActive()
                    && BasketSummary.of(basket).equals(summary);
        }

        SummaryEntity storedAs(Basket basket) {
            this.customerId = basket.customerId().value();
            this.active = basket.isActive();
            this.summary = BasketSummary.of(basket);
            return this;
        }
    }
}
