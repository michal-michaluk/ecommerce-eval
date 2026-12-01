package shop.shopping.basket;

import org.junit.jupiter.api.Test;

import shop.shopping.error.ShoppingException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The currency an empty basket is opened in: a deployment value normalised once, so a lower-case configuration and the
 * amounts it will be compared against are the same currency (element 03 RULE-2).
 *
 * <p>It is a unit test and not a case of {@code BasketConfigurationTest} because it reads one static function and no bean: the
 * normalisation is pure, so proving it needs no context and no database.
 */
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
