package shop.shopping.checkout;

import java.time.Instant;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import shop.shopping.checkout.OrderCompositionTest.OrderFixture;
import shop.shopping.order.Order;
import shop.shopping.order.OrderLine;

import static org.assertj.core.api.Assertions.assertThat;

class OrderHashTest {

    private static final String PREFIX = "sha256:";

    private static final int HEX_LENGTH = 64;

    @ParameterizedTest(name = "{0}")
    @MethodSource("otherContents")
    void hashesAnotherContentDifferently(OrderFixture.Variation variation) {
        assertThat(variation.order().orderHash()).isNotEqualTo(OrderFixture.anOrder().orderHash());
    }

    @Test
    void hashesTheSameContentAndInstantTheSameThreeWays() {
        Order once = OrderFixture.anOrder();
        Order twice = OrderFixture.anOrder();

        assertThat(twice.orderHash()).isEqualTo(once.orderHash());
        assertThat(twice).isEqualTo(once);
        assertThat(twice.hashCode()).isEqualTo(once.hashCode());
    }

    @Test
    void keepsTheInstantTheColumnHoldsWhenTheClockIsFiner() {
        Order micros = OrderFixture.anOrder();
        Order finer = OrderFixture.anOrderOf(
                OrderFixture.aFrozenCheckout(OrderFixture.aPickup(), OrderFixture.aConsumer()),
                OrderFixture.aRepricing(OrderFixture.aLine()), OrderFixture.PAY_DEFERRED,
                OrderFixture.PLACED_AT.plusNanos(123));

        assertThat(finer.placedAt()).isEqualTo(OrderFixture.PLACED_AT);
        assertThat(finer.placedAt()).isEqualTo(micros.placedAt());
        assertThat(finer.orderHash()).isEqualTo(micros.orderHash());
    }

    @Test
    void hashesAnotherCheckoutOfTheSameContentAndInstantTheSame() {
        Order theirs = OrderFixture.anOrderOf(OrderFixture.aFrozenCheckout(OrderFixture.OTHER_CHECKOUT_ID,
                        OrderFixture.OTHER_BASKET_ID, OrderFixture.aPickup(), OrderFixture.aConsumer()),
                OrderFixture.aRepricing(OrderFixture.aLine()), OrderFixture.PAY_DEFERRED, OrderFixture.PLACED_AT);
        Order mine = OrderFixture.anOrder();

        assertThat(theirs.orderHash()).isEqualTo(mine.orderHash());
        assertThat(theirs).isEqualTo(mine);
    }

    @Test
    void hashesTheLinesAscendingWhateverOrderTheyArrivedIn() {
        CheckoutProcess frozen = OrderFixture.aFrozenCheckout(OrderFixture.aPickup(), OrderFixture.aConsumer());
        Order descending = OrderFixture.anOrderOf(frozen, OrderFixture.theInstanceBLines(), OrderFixture.PAY_DEFERRED,
                OrderFixture.PLACED_AT);
        Order ascending = OrderFixture.anOrderOf(frozen, OrderFixture.theAscendingInstanceBLines(),
                OrderFixture.PAY_DEFERRED, OrderFixture.PLACED_AT);

        assertThat(descending.lines()).extracting(OrderLine::productNumber)
                .containsExactly(OrderFixture.UGREEN, OrderFixture.X_WING);
        assertThat(descending.orderHash()).isEqualTo(ascending.orderHash());
        assertThat(ascending.orderHash()).hasSize(PREFIX.length() + HEX_LENGTH).startsWith(PREFIX);
    }

    @Test
    void keepsTheHashItWasStoredWithInsteadOfRecomputingIt() {
        Order stored = OrderFixture.storedWith("sha256:9f2c0a1b4d0a7e");

        assertThat(stored.orderHash()).isEqualTo("sha256:9f2c0a1b4d0a7e");
        assertThat(stored).isNotEqualTo(OrderFixture.anOrder());
    }

    @Test
    void digestsTheVersionedFormAndNothingElse() {
        assertThat(OrderFixture.anOrder().orderHash())
                .isEqualTo("sha256:1074f92727cbd36ac8c344d56e48611de5b458c0c85f14adec0780c376c221ec");
    }

    static Stream<OrderFixture.Variation> otherContents() {
        return OrderFixture.otherContents();
    }
}
