package shop.shopping.basket;

import org.junit.jupiter.api.Test;

import shop.shopping.offer.Availability;

import static org.assertj.core.api.Assertions.assertThat;
import static shop.shopping.basket.BasketFixture.FIRST_OFFER;
import static shop.shopping.basket.BasketFixture.NOW;
import static shop.shopping.basket.BasketFixture.UGREEN;
import static shop.shopping.basket.BasketFixture.aBasketWith;
import static shop.shopping.basket.BasketFixture.aFirstItem;
import static shop.shopping.basket.BasketFixture.anItem;
import static shop.shopping.basket.BasketFixture.anItemReadAt;
import static shop.shopping.basket.OfferCatalogFixture.A_LATER_READ_AT;

class BasketTest {

    @Test
    void saysTwoSnapshotsAreTheSameWhenAReReadMovedOnlyTheReadInstant() {
        Basket readNow = aBasketWith(anItemReadAt(FIRST_OFFER, NOW)).toSnapshot();
        Basket readLater = aBasketWith(anItemReadAt(FIRST_OFFER, A_LATER_READ_AT)).toSnapshot();

        assertThat(readLater.equals(readNow)).isFalse();
        assertThat(readLater.saysTheSameAs(readNow)).isTrue();
    }

    @Test
    void tellsTwoSnapshotsApartByTheAvailabilityOfARow() {
        Basket available = aBasketWith(aFirstItem()).toSnapshot();
        Basket outOfStock = aBasketWith(anItem(FIRST_OFFER, UGREEN, 1, Availability.outOfStock())).toSnapshot();

        assertThat(outOfStock.saysTheSameAs(available)).isFalse();
    }
}
