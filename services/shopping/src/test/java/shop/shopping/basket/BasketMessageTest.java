package shop.shopping.basket;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static shop.shopping.basket.BasketFixture.BASKET_ID;
import static shop.shopping.basket.BasketFixture.CUSTOMER_ID;
import static shop.shopping.basket.BasketFixture.FIRST_OFFER;
import static shop.shopping.basket.BasketFixture.NOW;
import static shop.shopping.basket.BasketFixture.PLN;
import static shop.shopping.basket.BasketFixture.aBasketWith;
import static shop.shopping.basket.BasketFixture.aFirstItem;
import static shop.shopping.handover.HandoverFixture.theTotalsOfOneItem;

class BasketMessageTest {

    @Test
    void mapsEveryComponentOfTheSnapshot() {
        BasketEditor basket = aBasketWith(aFirstItem());
        basket.changeQuantity(FIRST_OFFER, 3);
        basket.handOver(NOW, theTotalsOfOneItem());
        basket.archive();
        KafkaIntegration.BasketMessage message = KafkaIntegration.BasketMessage.from(basket.toSnapshot());

        assertThat(message.basketId()).isEqualTo(BASKET_ID.value());
        assertThat(message.customerId()).isEqualTo(CUSTOMER_ID.value());
        assertThat(message.currency()).isEqualTo(PLN);
        assertThat(message.state()).isEqualTo(BasketState.archived.name());
        assertThat(message.lines()).singleElement().satisfies(line -> {
            assertThat(line.offerId()).isEqualTo(FIRST_OFFER);
            assertThat(line.quantity()).isEqualTo(3);
            assertThat(line.selected()).isTrue();
        });
        assertThat(message.revision()).isEqualTo(2);
    }
}
