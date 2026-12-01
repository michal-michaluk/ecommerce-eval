package shop.shopping.checkout;

import java.util.List;
import java.util.Map;

import shop.shopping.delivery.DeliveryMethod;
import shop.shopping.delivery.DeliveryMethodKind;
import shop.shopping.money.Money;
import shop.shopping.money.MoneyFixture;

/**
 * The receivers {@link CheckoutServiceTest} wires, built here because a receiver is wider than two constructor arguments: element
 * 04's catalogue as the shipped configuration states it, the receiver over it, and the same receiver over a catalogue that has
 * dropped the held method — the shape element 09 answers `METHOD_UNKNOWN` for (RULE-7, D24).
 *
 * <p>The catalogue is the two entries the deployment offers (`ALLEGRO_ONE_BOX` at `0`, `COURIER` at `14990`, D47); the method
 * {@link CheckoutProcessFixture#aCourierChoice()} holds is `COURIER`, which is why every test here states a policy for it.
 */
public class CheckoutServiceFixture {

    private CheckoutServiceFixture() {
    }

    /**
     * The receiving end over element 04's two shipped entries, deciding with the policy the caller states.
     *
     * @param checkouts the row store the receiver reads and writes
     * @param policy    element 09's decision, configured as the test needs it
     * @return the receiver a test accepts a handover on
     */
    public static CheckoutService receiverOver(CheckoutProcessRepository checkouts, DeliveryMethodsPolicy policy) {
        return new CheckoutService(checkouts, catalogueOf(aCourier(), aOneBox()), policy);
    }

    /**
     * The same receiver over a catalogue that no longer offers the held `COURIER` entry and excludes nothing by configuration,
     * so the only refusal it can answer is element 09's M1.
     *
     * @param checkouts the row store the receiver reads and writes
     * @return the receiver whose catalogue has dropped the held method
     */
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
