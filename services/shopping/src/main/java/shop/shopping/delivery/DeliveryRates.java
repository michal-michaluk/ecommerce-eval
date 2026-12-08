package shop.shopping.delivery;

import java.util.Objects;

import shop.shopping.customer.Channel;
import shop.shopping.money.Money;

public record DeliveryRates(long ratePerShipment, boolean freeWhenSmart) {

    public static DeliveryRates defaultRates() {
        return new DeliveryRates(9990, true);
    }

    public Money rateFor(Channel channel, String currency) {
        Objects.requireNonNull(channel, "channel");
        return freeWhenSmart && channel == Channel.smart
                ? Money.zero(currency)
                : new Money(ratePerShipment, currency);
    }
}
