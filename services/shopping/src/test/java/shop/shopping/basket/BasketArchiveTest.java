package shop.shopping.basket;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static shop.shopping.basket.BasketFixture.aBasketWith;
import static shop.shopping.basket.BasketFixture.aFirstItem;
import static shop.shopping.basket.BasketFixture.aSnapshotOf;
import static shop.shopping.basket.BasketFixture.anArchivedBasketWith;

class BasketArchiveTest {

    @Test
    void archivesTheBasketAnAcceptedOrderClosed() {
        BasketEditor basket = aBasketWith(aFirstItem());

        assertThat(basket.archive()).isTrue();
        assertThat(aSnapshotOf(basket).state()).isEqualTo(BasketState.archived);
        assertThat(basket.events).isEmpty();
    }

    @Test
    void answersThatAnArchivedBasketWasArchivedAlready() {
        BasketEditor basket = anArchivedBasketWith(aFirstItem());

        assertThat(basket.archive()).isFalse();
        assertThat(aSnapshotOf(basket).state()).isEqualTo(BasketState.archived);
    }
}
