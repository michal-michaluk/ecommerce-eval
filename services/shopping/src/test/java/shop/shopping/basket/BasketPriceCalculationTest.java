package shop.shopping.basket;

import org.junit.jupiter.api.Test;

import shop.shopping.error.ShoppingException;
import shop.shopping.money.Totals;
import shop.shopping.customer.Channel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static shop.shopping.basket.BasketPriceFixture.DELIVERY_RATE;
import static shop.shopping.basket.BasketPriceFixture.DISCOUNT;
import static shop.shopping.basket.BasketPriceFixture.EUR;
import static shop.shopping.basket.BasketPriceFixture.aBasketOf;
import static shop.shopping.basket.BasketPriceFixture.aBasketOfIn;
import static shop.shopping.basket.BasketPriceFixture.aCalculation;
import static shop.shopping.basket.BasketPriceFixture.aCalculationThatChargesSmart;
import static shop.shopping.basket.BasketPriceFixture.aDiscount;
import static shop.shopping.basket.BasketPriceFixture.aFirstItemInAnotherCurrency;
import static shop.shopping.basket.BasketPriceFixture.aPrice;
import static shop.shopping.basket.BasketPriceFixture.aPriceIn;
import static shop.shopping.basket.BasketPriceFixture.anAmount;
import static shop.shopping.basket.BasketPriceFixture.anItemWithQuantity;
import static shop.shopping.basket.BasketFixture.anItemPricedIn;
import static shop.shopping.basket.BasketPriceFixture.anUnavailableItemOfAnotherSeller;
import static shop.shopping.basket.BasketPriceFixture.deselected;
import static shop.shopping.basket.BasketPriceFixture.theFirstItem;
import static shop.shopping.basket.BasketPriceFixture.theFirstItemWithCatalogDiscount;
import static shop.shopping.basket.BasketPriceFixture.theSecondItem;
import static shop.shopping.basket.BasketPriceFixture.theSecondItemOutOfStock;
import static shop.shopping.basket.BasketPriceFixture.theThirdItemOfAnotherSeller;
import static shop.shopping.basket.BasketPriceFixture.twice;

class BasketPriceCalculationTest {

    @Test
    void s1SumsBothSelectedItemsAndChargesOneShipment() {
        Totals price = aCalculation().calculate(aBasketOf(theFirstItem(), theSecondItem()), Channel.standard);

        assertThat(price).isEqualTo(aPrice(164880, 0, DELIVERY_RATE, 174870));
    }

    @Test
    void s2PricesOnlyTheSelectedItem() {
        Totals price = aCalculation()
                .calculate(aBasketOf(theFirstItem(), deselected(theSecondItem())), Channel.standard);

        assertThat(price).isEqualTo(aPrice(99890, 0, DELIVERY_RATE, 109880));
    }

    @Test
    void s3MultipliesTheUnitPriceByTheQuantity() {
        Totals price = aCalculation().calculate(aBasketOf(twice(theFirstItem()), theSecondItem()), Channel.standard);

        assertThat(price).isEqualTo(aPrice(264770, 0, DELIVERY_RATE, 274760));
    }

    @Test
    void s4CountsAnOutOfStockRowWhileItIsSelected() {
        Totals price = aCalculation()
                .calculate(aBasketOf(theFirstItem(), theSecondItemOutOfStock()), Channel.standard);

        assertThat(price).isEqualTo(aPrice(164880, 0, DELIVERY_RATE, 174870));
    }

    @Test
    void s5ExcludesAnUnavailableRow() {
        Totals price = aCalculation()
                .calculate(aBasketOf(theFirstItem(), anUnavailableItemOfAnotherSeller()), Channel.standard);

        assertThat(price).isEqualTo(aPrice(99890, 0, DELIVERY_RATE, 109880));
    }

    @Test
    void s6ChargesNothingForDeliveryOnSmart() {
        Totals price = aCalculation().calculate(aBasketOf(theFirstItem(), theSecondItem()), Channel.smart);

        assertThat(price).isEqualTo(aPrice(164880, 0, 0, 164880));
    }

    @Test
    void s7ReportsTheCatalogDiscountWithoutAddingItToTheTotal() {
        Totals price = aCalculation()
                .calculate(aBasketOf(theFirstItemWithCatalogDiscount(), theSecondItem()), Channel.standard);

        assertThat(price.productValue()).isEqualTo(anAmount(154880));
        assertThat(price.discountValue()).isEqualTo(aDiscount(DISCOUNT));
        assertThat(price.delivery()).isEqualTo(anAmount(DELIVERY_RATE));
        assertThat(price.totalWithDelivery()).isEqualTo(anAmount(164870));
    }

    @Test
    void s8ChargesOneRatePerSellerShipment() {
        Totals price = aCalculation()
                .calculate(aBasketOf(theFirstItem(), theThirdItemOfAnotherSeller()), Channel.standard);

        assertThat(price).isEqualTo(aPrice(164880, 0, 19980, 184860));
    }

    @Test
    void s9PricesNothingSelectedAsZeroAmounts() {
        BasketPriceCalculation calculation = aCalculation();
        Basket nothingSelected = aBasketOf(deselected(theFirstItem()), deselected(theSecondItem()));

        assertThat(calculation.calculate(nothingSelected, Channel.standard)).isEqualTo(aPrice(0, 0, 0, 0));
        assertThat(calculation.calculate(aBasketOf(), Channel.standard)).isEqualTo(aPrice(0, 0, 0, 0));
    }

    @Test
    void s10RefusesAZeroQuantity() {
        assertThatThrownBy(() -> anItemWithQuantity(0))
                .isInstanceOfSatisfying(ShoppingException.class, refused -> assertThat(refused.error())
                        .isEqualTo(ShoppingException.Error.QUANTITY_NOT_POSITIVE));
    }

    @Test
    void s11RefusesAnItemPricedInAnotherCurrency() {
        BasketPriceCalculation calculation = aCalculation();
        Basket basket = aBasketOf(aFirstItemInAnotherCurrency());

        assertThatThrownBy(() -> calculation.calculate(basket, Channel.standard))
                .isInstanceOfSatisfying(ShoppingException.class, refused -> assertThat(refused.error())
                        .isEqualTo(ShoppingException.Error.CURRENCY_MISMATCH));
    }

    @Test
    void s12CountsNothingForADeselectedOutOfStockRow() {
        Totals price = aCalculation()
                .calculate(aBasketOf(theFirstItem(), deselected(theSecondItemOutOfStock())), Channel.standard);

        assertThat(price).isEqualTo(aPrice(99890, 0, DELIVERY_RATE, 109880));
    }

    @Test
    void multipliesTheDiscountByTheQuantity() {
        Totals price = aCalculation()
                .calculate(aBasketOf(twice(theFirstItemWithCatalogDiscount()), theSecondItem()), Channel.standard);

        assertThat(price).isEqualTo(aPrice(244770, 20000, DELIVERY_RATE, 254760));
    }

    @Test
    void chargesSmartDeliveryWhenTheConfigurationDoesNotFreeIt() {
        Totals price = aCalculationThatChargesSmart()
                .calculate(aBasketOf(theFirstItem(), theSecondItem()), Channel.smart);

        assertThat(price).isEqualTo(aPrice(164880, 0, DELIVERY_RATE, 174870));
    }

    @Test
    void pricesInTheCurrencyTheBasketHolds() {
        Totals price = aCalculation()
                .calculate(aBasketOfIn(EUR, anItemPricedIn(BasketFixture.FIRST_OFFER, EUR)), Channel.standard);

        assertThat(price).isEqualTo(aPriceIn(EUR, 99890, 0, DELIVERY_RATE, 109880));
    }
}
