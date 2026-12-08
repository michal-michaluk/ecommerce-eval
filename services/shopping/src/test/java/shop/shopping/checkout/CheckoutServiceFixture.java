package shop.shopping.checkout;

import java.util.List;
import java.util.Map;

import shop.shopping.delivery.DeliveryMethod;
import shop.shopping.delivery.DeliveryMethodKind;
import shop.shopping.money.Money;
import shop.shopping.money.MoneyFixture;

public class CheckoutServiceFixture {

    private CheckoutServiceFixture() {
    }

    public static CheckoutService receiverOver(CheckoutProcessRepository checkouts, DeliveryMethodsPolicy policy) {
        return new CheckoutService(checkouts, catalogueOf(aCourier(), aOneBox()), policy);
    }

    public static CheckoutService receiverWithoutTheCourier(CheckoutProcessRepository checkouts) {
        return new CheckoutService(checkouts, catalogueOf(aOneBox()), new FixtureDeliveryMethodsPolicy(Map.of()));
    }

    private static DeliveryMethods catalogueOf(DeliveryMethod... methods) {
        return new ConfiguredDeliveryMethods(List.of(methods));
    }

    private static DeliveryMethod aCourier() {
        return new DeliveryMethod("COURIER", "Kurier", DeliveryMethodKind.address,
                new Money(CheckoutProcessFixture.COURIER_PRICE, MoneyFixture.PLN), null, true,
                "dostawa 1–2 dni robocze", List.of());
    }

    private static DeliveryMethod aOneBox() {
        return new DeliveryMethod("ALLEGRO_ONE_BOX", "Allegro Delivery", DeliveryMethodKind.point,
                Money.zero(MoneyFixture.PLN), null, true, "dostawa jutro – kup do 17:50", List.of());
    }
}
