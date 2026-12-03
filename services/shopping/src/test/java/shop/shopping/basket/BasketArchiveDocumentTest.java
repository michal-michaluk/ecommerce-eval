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

/**
 * The one cross-slice port through the stored document: an accepted order closes the basket (element 03 RULE-11, D23), and the
 * row {@code GET /baskets} answers stops calling it active — otherwise the customer would be offered an editable basket their
 * own commands refuse. A second call is the retry Q-03-2 requires and writes nothing; an identity no basket carries is the
 * slice's own {@code BASKET_NOT_FOUND}.
 *
 * <p>Every read after a call flushes and clears the persistence context first, so the document is read back from its JSONB
 * column and the row from its own table, never from the instances the call left in memory. The read that answers a customer's
 * basket is checked against the repository rather than {@code BasketService.basketOf}: that method runs outside the test's
 * transaction ({@code NOT_SUPPORTED}), so it cannot see the archive this test has not committed.
 */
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

    /** An active basket of a customer of its own, with the row the list route answers already written for it. */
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
