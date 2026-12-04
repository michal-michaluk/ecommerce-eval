package shop.shopping.checkout;

import java.time.Instant;
import java.util.List;

import shop.shopping.customer.Address;
import shop.shopping.customer.CustomerProfile;
import shop.shopping.customer.Recipient;
import shop.shopping.delivery.DeliveryChoice;
import shop.shopping.handover.HandoverFixture;
import shop.shopping.money.Money;
import shop.shopping.money.MoneyFixture;

public class CheckoutProcessFixture {

    public static final String CHECKOUT_ID = "CO-3f7a91c4";

    public static final long REVISION = 7;

    public static final long NEWER_REVISION = 9;

    public static final String ORDER_HASH = "sha256:9f2c0a1b";

    public static final String ORDER_BODY =
            "{\"orderHash\":\"sha256:9f2c0a1b\",\"payment\":{\"methodCode\":\"PAY_DEFERRED\"}}";

    public static final Instant PLACED_AT = Instant.parse("2026-11-26T10:00:00Z");

    public static final String PROCESSING_ID = "OP-2026-0001";

    public static final String FULFILMENT_STATE = "pending";

    public static final String COURIER = "COURIER";

    public static final long COURIER_PRICE = 14990;

    private CheckoutProcessFixture() {
    }

    public static CheckoutProcessEditor aCheckout() {
        return CheckoutProcessEditor.open(HandoverFixture.aHandover(REVISION), CHECKOUT_ID);
    }

    public static CheckoutProcessEditor aFilledCheckout() {
        CheckoutProcessEditor checkout = aCheckout();
        checkout.chooseDelivery(aCourierChoice());
        checkout.saveRecipient(aRecipient());
        return checkout;
    }

    public static CheckoutProcessEditor aFrozenCheckout() {
        CheckoutProcessEditor checkout = aFilledCheckout();
        checkout.confirm(ORDER_HASH, ORDER_BODY, PLACED_AT, aPaidTotal());
        return checkout;
    }

    public static CheckoutProcessEditor anOrderedCheckout() {
        CheckoutProcessEditor checkout = aFrozenCheckout();
        checkout.markOrdered(PROCESSING_ID, FULFILMENT_STATE);
        return checkout;
    }

    public static Money aPaidTotal() {
        return new Money(344750, MoneyFixture.PLN);
    }

    public static DeliveryChoice aCourierChoice() {
        return new DeliveryChoice(COURIER, new Money(COURIER_PRICE, MoneyFixture.PLN), anAddressLocation());
    }

    public static DeliveryChoice aPickupChoice() {
        return new DeliveryChoice("ALLEGRO_ONE_BOX", Money.zero(MoneyFixture.PLN), aPointLocation());
    }

    public static DeliveryChoice aChoiceWithoutADestination() {
        return new DeliveryChoice(COURIER, new Money(COURIER_PRICE, MoneyFixture.PLN), new DeliveryChoice.Location(null, null));
    }

    public static DeliveryChoice.Location aPointLocation() {
        return new DeliveryChoice.Location("POINT-WRO-001", null);
    }

    public static DeliveryChoice.Location anAddressLocation() {
        return new DeliveryChoice.Location(null, anAddress());
    }

    public static Address anAddress() {
        return new Address("ul. Mineralna 5", "Kraków", "30-001", "PL");
    }

    public static Recipient aRecipient() {
        return new Recipient("Jan Kowalski", "+48512345678", anAddress(), anInvoicingThatIsNotWanted());
    }

    public static CustomerProfile aCustomerProfile() {
        return new CustomerProfile("Celina Klient", "+48504773082",
                new Address("Żwirki i Wigury 7/9", "Wrocław", "54-621", "PL"), List.of());
    }

    public static CustomerProfile aCustomerProfileWithoutAPhoneAndAnAddress() {
        return new CustomerProfile("Celina Klient", null, null, List.of());
    }

    public static Recipient anInvoicedRecipient() {
        return new Recipient("Jan Kowalski", "+48512345678", anAddress(),
                new Recipient.Invoicing(true, "Bottega AI Sp. z o.o.", "6761234567"));
    }

    public static Recipient.Invoicing anInvoicingThatIsNotWanted() {
        return new Recipient.Invoicing(false, "Bottega AI Sp. z o.o.", "6761234567");
    }

    public static Recipient.Invoicing anInvoicingWithoutTaxId() {
        return new Recipient.Invoicing(true, "Bottega AI Sp. z o.o.", null);
    }
}
