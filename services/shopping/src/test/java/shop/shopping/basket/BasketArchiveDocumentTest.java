package shop.shopping.basket;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import shop.shopping.IntegrationTest;
import shop.shopping.order.BasketArchive;
import shop.shopping.error.ShoppingException;
import shop.shopping.customer.CustomerId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static shop.shopping.basket.BasketFixture.aBasketFor;
import static shop.shopping.basket.BasketFixture.aFreshCustomer;
import static shop.shopping.basket.BasketFixture.anOrderClosing;

@IntegrationTest
class BasketArchiveDocumentTest {

    @Autowired
    BasketArchive archive;

    @Autowired
    BasketService service;

    @Autowired
    BasketsProjection projection;

    @Autowired
    BasketsProjection.SummaryRows summaries;

    @Autowired
    DocumentBasketRepository baskets;

    @Autowired
    JdbcTemplate jdbc;

    @PersistenceContext
    EntityManager entityManager;

    @Test
    void archivesTheBasketAnOrderClosed() {
        BasketId basketId = aListedBasket();

        assertThat(archive.archive(anOrderClosing(basketId))).isTrue();

        assertThat(reloaded(basketId).state()).isEqualTo(BasketState.archived);
    }

    @Test
    void stopsAnsweringTheArchivedBasketAsAnActiveOne() {
        BasketId basketId = aListedBasket();

        archive.archive(anOrderClosing(basketId));
        entityManager.flush();
        entityManager.clear();

        assertThat(summaries.findById(basketId.value()).orElseThrow().summary().state())
                .isEqualTo(BasketState.archived);
        assertThat(summaries.findAllByCustomerIdAndActive(ownerOf(basketId).value(), true))
                .noneMatch(row -> row.summary().basketId().equals(basketId.value()));
    }

    @Test
    void noLongerAnswersTheArchivedBasketAsTheCustomersActiveOne() {
        BasketId basketId = aListedBasket();
        CustomerId customer = ownerOf(basketId);

        archive.archive(anOrderClosing(basketId));

        assertThat(baskets.findActiveFor(customer)).isEmpty();
        baskets.save(aBasketFor(BasketId.minted(), customer));
        assertThat(baskets.findActiveFor(customer)).get()
                .satisfies(active -> assertThat(active.toSnapshot().basketId()).isNotEqualTo(basketId));
    }

    @Test
    void writesNothingWhenTheBasketWasArchivedAlready() {
        BasketId basketId = aListedBasket();
        archive.archive(anOrderClosing(basketId));
        entityManager.flush();
        long basketVersion = basketVersionOf(basketId);
        long summaryVersion = summaryVersionOf(basketId);

        assertThat(archive.archive(anOrderClosing(basketId))).isFalse();

        assertThat(basketVersionOf(basketId)).isEqualTo(basketVersion);
        assertThat(summaryVersionOf(basketId)).isEqualTo(summaryVersion);
    }

    @Test
    void refusesABasketThatDoesNotExist() {
        BasketId unknown = BasketId.minted();

        assertThatThrownBy(() -> archive.archive(anOrderClosing(unknown)))
                .isInstanceOfSatisfying(ShoppingException.class, refused -> assertThat(refused.error())
                        .isEqualTo(ShoppingException.Error.BASKET_NOT_FOUND));
    }

    private BasketId aListedBasket() {
        CustomerId customer = aFreshCustomer();
        BasketId basketId = service.basketOf(customer).basketId();
        projection.summariesOf(customer);
        return basketId;
    }

    private CustomerId ownerOf(BasketId basketId) {
        return reloaded(basketId).customerId();
    }

    private Basket reloaded(BasketId basketId) {
        entityManager.flush();
        entityManager.clear();
        return baskets.get(basketId.value()).orElseThrow().toSnapshot();
    }

    private long basketVersionOf(BasketId basketId) {
        return jdbc.queryForObject("select version from basket where basket_id = ?", Long.class, basketId.value());
    }

    private long summaryVersionOf(BasketId basketId) {
        return jdbc.queryForObject("select version from basket_summary where basket_id = ?", Long.class,
                basketId.value());
    }
}
