package shop.shopping.basket;

import org.junit.jupiter.api.Test;

import shop.shopping.error.ShoppingException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BasketCurrencyCodeTest {

    @Test
    void readsALowerCaseCodeAsItsCanonicalForm() {
        assertThat(BasketConfiguration.currencyCode("pln")).isEqualTo("PLN");
        assertThat(BasketConfiguration.currencyCode(" Pln ")).isEqualTo("PLN");
    }

    @Test
    void refusesACodeIso4217DoesNotGiveADecimalScale() {
        assertThatThrownBy(() -> BasketConfiguration.currencyCode("ZZZ"))
                .isInstanceOfSatisfying(ShoppingException.class, refused -> assertThat(refused.error())
                        .isEqualTo(ShoppingException.Error.CURRENCY_UNSUPPORTED));
    }
}
