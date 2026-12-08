package shop.shopping.basket;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import shop.shopping.IntegrationTest;
import shop.shopping.JsonAssert;

import static org.assertj.core.api.Assertions.assertThat;
import static shop.shopping.basket.BasketFixture.FIRST_OFFER;
import static shop.shopping.basket.BasketFixture.aBasketOf;
import static shop.shopping.basket.BasketFixture.aFirstItem;
import static shop.shopping.basket.BasketFixture.aFreshCustomer;

@IntegrationTest
class BasketOutboxTest {

    @Autowired
    DocumentBasketRepository baskets;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    PlatformTransactionManager transactionManager;

    @Test
    void appendsOneRowCarryingTheSnapshotOfAChangedSave() {
        BasketEditor basket = aStoredBasket();
        basket.changeQuantity(FIRST_OFFER, 3);

        baskets.save(basket);

        Basket snapshot = basket.toSnapshot();
        assertThat(outboxRowsOf(snapshot)).hasSize(2);
        Map<String, Object> row = lastRowOf(snapshot);
        assertThat(row).containsEntry("topic", "basket").containsEntry("msg_key", snapshot.basketId().value());
        JsonAssert.assertThat(payloadOf(row)).isExactlyLike("""
                {
                  "basketId": "%s",
                  "customerId": "%s",
                  "currency": "PLN",
                  "state": "active",
                  "lines": [{"offerId": "OF-1001", "quantity": 3, "selected": true}],
                  "revision": 1
                }""", snapshot.basketId().value(), snapshot.customerId().value());
    }

    @Test
    void appendsARowForACreatedBasketThatEmittedNoDomainEvent() {
        BasketEditor created = aFreshBasket();

        baskets.save(created);

        assertThat(created.events).isEmpty();
        assertThat(outboxRowsOf(created.toSnapshot())).hasSize(1);
    }

    @Test
    void appendsARowForAnArchiveThatEmittedNoDomainEvent() {
        BasketEditor basket = aStoredBasket();
        BasketEditor reloaded = reloaded(basket);
        assertThat(reloaded.archive()).isTrue();

        baskets.save(reloaded);

        assertThat(reloaded.events).isEmpty();
        assertThat(outboxRowsOf(basket.toSnapshot())).hasSize(2);
        JsonAssert.assertThat(payloadOf(lastRowOf(basket.toSnapshot()))).hasFieldsLike("""
                {"state": "archived"}""");
    }

    @Test
    void appendsARowForAnObservedOfferThatEmittedNoDomainEvent() {
        BasketEditor basket = aStoredBasket();
        BasketEditor reloaded = reloaded(basket);
        assertThat(reloaded.applyObservation(observedAsOutOfStock())).isTrue();

        baskets.save(reloaded);

        assertThat(reloaded.events).isEmpty();
        assertThat(outboxRowsOf(basket.toSnapshot())).hasSize(2);
    }

    @Test
    void appendsNothingWhenAReloadedBasketIsSavedUnchanged() {
        BasketEditor basket = aStoredBasket();
        BasketEditor unchanged = reloaded(basket);

        baskets.save(unchanged);

        assertThat(unchanged.events).isEmpty();
        assertThat(outboxRowsOf(basket.toSnapshot())).hasSize(1);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void appendsNothingWhenTheWriteRollsBack() {
        BasketEditor basket = aFreshBasket();
        basket.changeQuantity(FIRST_OFFER, 3);

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            baskets.save(basket);
            status.setRollbackOnly();
        });

        assertThat(outboxRowsOf(basket.toSnapshot())).isEmpty();
    }

    private BasketEditor aStoredBasket() {
        BasketEditor basket = aFreshBasket();
        baskets.save(basket);
        return basket;
    }

    private BasketEditor reloaded(BasketEditor basket) {
        return baskets.get(basket.toSnapshot().basketId().value()).orElseThrow();
    }

    private static BasketEditor aFreshBasket() {
        return aBasketOf(BasketId.minted(), aFreshCustomer(), aFirstItem());
    }

    private static OfferObservationCommand observedAsOutOfStock() {
        return OfferObservationCommand.of(OfferCatalogFixture.anOfferOnSaleWithStock(OfferCatalogFixture.NO_UNITS));
    }

    private List<Map<String, Object>> outboxRowsOf(Basket snapshot) {
        return jdbc.queryForList("select topic, msg_key, payload from outbox where msg_key = ? order by id",
                snapshot.basketId().value());
    }

    private Map<String, Object> lastRowOf(Basket snapshot) {
        List<Map<String, Object>> rows = outboxRowsOf(snapshot);
        return rows.get(rows.size() - 1);
    }

    private static String payloadOf(Map<String, Object> row) {
        return new String((byte[]) row.get("payload"), StandardCharsets.UTF_8);
    }
}
