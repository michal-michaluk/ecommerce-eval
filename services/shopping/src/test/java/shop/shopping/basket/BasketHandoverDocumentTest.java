package shop.shopping.basket;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

import shop.shopping.IntegrationTest;
import shop.shopping.customer.CustomerId;
import shop.shopping.handover.HandoverAnswer;

import static org.assertj.core.api.Assertions.assertThat;
import static shop.shopping.basket.BasketFixture.FIRST_OFFER;
import static shop.shopping.basket.BasketFixture.aBasketOf;
import static shop.shopping.basket.BasketFixture.aCallerOf;
import static shop.shopping.basket.BasketFixture.aFirstItem;
import static shop.shopping.basket.BasketFixture.aFreshCustomer;

@IntegrationTest
@Import(BasketEstimateConfiguration.class)
@TestMethodOrder(MethodOrderer.MethodName.class)
class BasketHandoverDocumentTest {

    @Autowired
    DocumentBasketRepository baskets;

    @Autowired
    BasketService service;

    @Autowired
    OfferCatalog offers;

    @PersistenceContext
    EntityManager entityManager;

    CustomerId owner;

    @Test
    void answersTheSameHandoverAfterTheBasketWasRehydrated() {
        BasketId basketId = aStoredBasket();

        HandoverAnswer first = service.handOver(basketId, aCallerOf(owner));
        entityManager.flush();
        entityManager.clear();
        HandoverAnswer repeated = service.handOver(basketId, aCallerOf(owner));

        assertThat(repeated).isEqualTo(first);
        assertThat(repeated.revision()).isEqualTo(first.revision());
        assertThat(baskets.get(basketId.value()).orElseThrow().toSnapshot().lastHandover()).isNotNull();
    }

    @Test
    void answersANewRevisionAfterTheRehydratedBasketChanged() {
        BasketId basketId = aStoredBasket();

        HandoverAnswer first = service.handOver(basketId, aCallerOf(owner));
        entityManager.flush();
        entityManager.clear();
        service.changeQuantity(basketId, FIRST_OFFER, 2);
        HandoverAnswer second = service.handOver(basketId, aCallerOf(owner));

        assertThat(second.revision()).isGreaterThan(first.revision());
    }

    private BasketId aStoredBasket() {
        BasketId basketId = BasketId.minted();
        ((FixtureOfferCatalog) offers).failingWith(FixtureOfferCatalog.Failure.malformedRequest);
        owner = aFreshCustomer();
        baskets.save(aBasketOf(basketId, owner, aFirstItem()));
        return basketId;
    }
}
