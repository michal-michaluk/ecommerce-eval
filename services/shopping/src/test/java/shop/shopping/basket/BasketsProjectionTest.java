package shop.shopping.basket;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import shop.shopping.IntegrationTest;
import shop.shopping.JsonAssert;
import shop.shopping.customer.CustomerId;

import static org.assertj.core.api.Assertions.assertThat;
import static shop.shopping.basket.BasketFixture.aFreshCustomer;

@IntegrationTest
class BasketsProjectionTest {

    @Autowired
    BasketsProjection projection;
    @Autowired
    BasketsProjection.SummaryRows summaries;
    @PersistenceContext
    EntityManager entityManager;

    @Test
    void createsTheBasketTheCustomerHasNoneOfAndAnswersItsRow() {
        CustomerId customer = aFreshCustomer();

        assertThat(projection.summariesOf(customer)).singleElement()
                .satisfies(summary -> assertThat(summary.basketId()).startsWith("B-"));
        JsonAssert.assertThat(projection.summariesOf(customer)).isExactlyLike("""
                [ { "basketId": "%s", "state": "active", "currency": "PLN" } ]
                """, projection.summariesOf(customer).get(0).basketId());
    }

    @Test
    void answersTheSameBasketOnEveryLaterRead() {
        CustomerId customer = aFreshCustomer();

        String first = projection.summariesOf(customer).get(0).basketId();
        String second = projection.summariesOf(customer).get(0).basketId();

        assertThat(second).isEqualTo(first);
        assertThat(projection.summariesOf(customer)).hasSize(1);
    }

    @Test
    void keepsOneCustomersRowFromAnsweringAnother() {
        CustomerId first = aFreshCustomer();
        CustomerId second = aFreshCustomer();

        assertThat(projection.summariesOf(first).get(0).basketId())
                .isNotEqualTo(projection.summariesOf(second).get(0).basketId());
    }

    @Test
    void rewritesTheRowOnlyWhenTheBasketSaysSomethingTheRowDoesNot() {
        CustomerId customer = aFreshCustomer();
        String basketId = projection.summariesOf(customer).get(0).basketId();
        long writtenOnce = versionOf(basketId);

        projection.summariesOf(customer);

        assertThat(versionOf(basketId)).isEqualTo(writtenOnce);
    }

    @Test
    void rewritesARowThatContradictsTheBasketAndBumpsItsVersion() {
        CustomerId customer = aFreshCustomer();
        String basketId = projection.summariesOf(customer).get(0).basketId();
        long writtenOnce = versionOf(basketId);
        entityManager.createNativeQuery("update basket_summary set active = false where basket_id = :basketId")
                .setParameter("basketId", basketId)
                .executeUpdate();
        entityManager.clear();

        projection.summariesOf(customer);

        assertThat(versionOf(basketId)).isGreaterThan(writtenOnce);
    }

    private long versionOf(String basketId) {
        return summaries.findById(basketId).orElseThrow().version();
    }}
