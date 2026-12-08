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
import static shop.shopping.basket.OfferCatalogFixture.A_LATER_READ_AT;
import static shop.shopping.basket.OfferCatalogFixture.LIST_PRICE;
import static shop.shopping.basket.OfferCatalogFixture.NO_UNITS;
import static shop.shopping.basket.OfferCatalogFixture.aCommandOf;
import static shop.shopping.basket.OfferCatalogFixture.aPriceChangeOf;
import static shop.shopping.basket.OfferCatalogFixture.anOfferOnSaleWithStockReadAt;

@IntegrationTest
class BasketOutboxTest {

    @Autowired
    DocumentBasketRepository baskets;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    PlatformTransactionManager transactionManager;

    @Test
    void publishesTheSnapshotOfAChangedSave() {
        BasketEditor basket = aStoredBasket();
        basket.changeQuantity(FIRST_OFFER, 3);

        baskets.save(basket);

        Basket snapshot = basket.toSnapshot();
        assertThat(publishedOf(snapshot)).hasSize(2);
        Map<String, Object> row = lastPublishedOf(snapshot);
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
        assertThat(rowsOf(snapshot)).isZero();
    }

    @Test
    void publishesAMessageForACreatedBasketThatEmittedNoDomainEvent() {
        BasketEditor created = aFreshBasket();

        baskets.save(created);

        assertThat(created.events).isEmpty();
        assertThat(publishedOf(created.toSnapshot())).hasSize(1);
    }

    @Test
    void writesTheOnlyRowOfAnArchiveAsATombstone() {
        BasketEditor basket = aStoredBasket();
        BasketEditor reloaded = reloaded(basket);
        assertThat(reloaded.archive()).isTrue();

        baskets.save(reloaded);

        assertThat(reloaded.events).isEmpty();
        List<byte[]> payloads = payloadsOf(basket.toSnapshot());
        assertThat(payloads).hasSize(2);
        assertThat(payloads.get(0)).isNotEmpty();
        assertThat(payloads.get(1)).isNull();
        assertThat(rowsOf(basket.toSnapshot())).isZero();
    }

    @Test
    void writesOneTombstoneWhenAnArchivedBasketIsSavedAgain() {
        BasketEditor basket = aStoredBasket();
        BasketEditor reloaded = reloaded(basket);
        assertThat(reloaded.archive()).isTrue();
        baskets.save(reloaded);
        BasketEditor archivedAgain = reloaded(basket);

        assertThat(archivedAgain.archive()).isFalse();
        baskets.save(archivedAgain);

        List<byte[]> payloads = payloadsOf(basket.toSnapshot());
        assertThat(payloads).hasSize(2);
        assertThat(payloads.get(1)).isNull();
    }

    @Test
    void publishesNothingForAReReadThatChangesNoContent() {
        BasketEditor basket = aStoredBasket();
        BasketEditor firstRead = reloaded(basket);
        assertThat(firstRead.applyObservation(observedAsOutOfStock())).isTrue();
        baskets.save(firstRead);
        BasketEditor secondRead = reloaded(basket);

        assertThat(secondRead.applyObservation(aCommandOf(anOfferOnSaleWithStockReadAt(NO_UNITS, A_LATER_READ_AT))))
                .isTrue();
        baskets.save(secondRead);

        assertThat(publishedOf(basket.toSnapshot())).hasSize(2);
        assertThat(rowsOf(basket.toSnapshot())).isZero();
        assertThat(storedReadAtOf(basket.toSnapshot())).isEqualTo(A_LATER_READ_AT.toString());
    }

    @Test
    void publishesOneRecordForAReReadThatMovesThePrice() {
        BasketEditor basket = aStoredBasket();
        BasketEditor reloaded = reloaded(basket);

        assertThat(reloaded.applyObservation(aPriceChangeOf(FIRST_OFFER, A_LATER_READ_AT, LIST_PRICE))).isTrue();
        baskets.save(reloaded);

        assertThat(publishedOf(basket.toSnapshot())).hasSize(2);
        assertThat(rowsOf(basket.toSnapshot())).isZero();
    }

    @Test
    void publishesAMessageForAnObservedOfferThatEmittedNoDomainEvent() {
        BasketEditor basket = aStoredBasket();
        BasketEditor reloaded = reloaded(basket);
        assertThat(reloaded.applyObservation(observedAsOutOfStock())).isTrue();

        baskets.save(reloaded);

        assertThat(reloaded.events).isEmpty();
        assertThat(publishedOf(basket.toSnapshot())).hasSize(2);
    }

    @Test
    void publishesNothingWhenAReloadedBasketIsSavedUnchanged() {
        BasketEditor basket = aStoredBasket();
        BasketEditor unchanged = reloaded(basket);

        baskets.save(unchanged);

        assertThat(unchanged.events).isEmpty();
        assertThat(publishedOf(basket.toSnapshot())).hasSize(1);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void publishesNothingWhenTheWriteRollsBack() {
        BasketEditor basket = aFreshBasket();
        basket.changeQuantity(FIRST_OFFER, 3);

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            baskets.save(basket);
            status.setRollbackOnly();
        });

        assertThat(publishedOf(basket.toSnapshot())).isEmpty();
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

    private List<Map<String, Object>> publishedOf(Basket snapshot) {
        return jdbc.queryForList("select topic, msg_key, payload from outbox_capture where msg_key = ? order by id",
                snapshot.basketId().value());
    }

    private int rowsOf(Basket snapshot) {
        return jdbc.queryForObject("select count(*) from outbox where msg_key = ?", Integer.class,
                snapshot.basketId().value());
    }

    private Map<String, Object> lastPublishedOf(Basket snapshot) {
        List<Map<String, Object>> rows = publishedOf(snapshot);
        return rows.get(rows.size() - 1);
    }

    private List<byte[]> payloadsOf(Basket snapshot) {
        return jdbc.queryForList("select payload from outbox_capture where msg_key = ? order by id", byte[].class,
                snapshot.basketId().value());
    }

    private String storedReadAtOf(Basket snapshot) {
        return jdbc.queryForObject(
                "select snapshot -> 'items' -> 0 ->> 'readAt' from basket where basket_id = ?",
                String.class, snapshot.basketId().value());
    }

    private static String payloadOf(Map<String, Object> row) {
        return new String((byte[]) row.get("payload"), StandardCharsets.UTF_8);
    }
}
