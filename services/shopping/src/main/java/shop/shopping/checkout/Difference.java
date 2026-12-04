package shop.shopping.checkout;

import java.util.Objects;

import shop.shopping.money.Money;
import shop.shopping.error.ShoppingException;

record Difference(Movement productValue, Movement delivery, Movement totalWithDelivery) {

    Difference {
        Objects.requireNonNull(productValue, "productValue");
        Objects.requireNonNull(delivery, "delivery");
        Objects.requireNonNull(totalWithDelivery, "totalWithDelivery");
    }

    record Movement(DifferenceDirection direction, Money amount) {

        Movement {
            Objects.requireNonNull(direction, "direction");
            Objects.requireNonNull(amount, "amount");
            ensureDirectionAndAmountAgree(direction, amount);
        }

        private static void ensureDirectionAndAmountAgree(DifferenceDirection direction, Money amount) {
            if (direction == DifferenceDirection.same && amount.amount() != 0) {
                throw new IllegalArgumentException("a same movement states no amount, got " + amount.amount());
            }
            if (direction != DifferenceDirection.same && amount.amount() == 0) {
                throw new IllegalArgumentException("a " + direction + " movement states a positive amount");
            }
        }

        static Movement between(Money now, Money before) {
            ensureSameCurrency(now, before);
            int order = Long.compare(now.amount(), before.amount());
            if (order == 0) {
                return new Movement(DifferenceDirection.same, Money.zero(before.currency()));
            }
            return order < 0
                    ? new Movement(DifferenceDirection.cheaper, before.minus(now))
                    : new Movement(DifferenceDirection.dearer, now.minus(before));
        }

        private static void ensureSameCurrency(Money now, Money before) {
            if (!now.currency().equals(before.currency())) {
                throw new ShoppingException(ShoppingException.Error.CURRENCY_MISMATCH,
                        now.currency(), before.currency());
            }
        }
    }
}
