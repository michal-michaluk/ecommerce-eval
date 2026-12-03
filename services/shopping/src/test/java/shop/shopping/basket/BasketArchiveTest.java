package shop.shopping.basket;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static shop.shopping.basket.BasketFixture.aBasketWith;
import static shop.shopping.basket.BasketFixture.aFirstItem;
import static shop.shopping.basket.BasketFixture.aSnapshotOf;
import static shop.shopping.basket.BasketFixture.anArchivedBasketWith;

/**
 * Element 03 RULE-11 in the aggregate: an accepted order closes the basket (D23), and the one op that closes it is the one op
 * that answers a terminal basket instead of refusing it — the order's retry is a no-op, never an error (Q-03-2, Q-03-5).
 */
class BasketArchiveTest {

    @Test
    void archivesTheBasketAnAcceptedOrderClosed() {
        BasketEditor basket = aBasketWith(aFirstItem());

        assertThat(basket.archive()).isTrue();
        assertThat(aSnapshotOf(basket).state()).isEqualTo(BasketState.archived);
    }

    @Test
    void answersThatAnArchivedBasketWasArchivedAlready() {
        BasketEditor basket = anArchivedBasketWith(aFirstItem());

        assertThat(basket.archive()).isFalse();
        assertThat(aSnapshotOf(basket).state()).isEqualTo(BasketState.archived);
    }
}
