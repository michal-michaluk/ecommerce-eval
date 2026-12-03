package shop.shopping.checkout;

import java.lang.reflect.RecordComponent;
import java.time.Instant;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import shop.shopping.customer.Address;
import shop.shopping.customer.Recipient;
import shop.shopping.delivery.DeliveryChoice;
import shop.shopping.handover.HandoverFixture;
import shop.shopping.money.Money;
import shop.shopping.money.MoneyFixture;
import shop.shopping.money.Totals;
import shop.shopping.error.ShoppingException;
import shop.shopping.order.Order;
import shop.shopping.order.OrderDelivery;
import shop.shopping.order.OrderInvoicing;
import shop.shopping.order.OrderLine;
import shop.shopping.order.OrderLocation;
import shop.shopping.order.OrderPayment;
import shop.shopping.payment.PaymentConfirmation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static shop.shopping.error.ShoppingException.Error.ORDER_INCOMPLETE;
import static shop.shopping.error.ShoppingException.Error.ORDER_LINE_DUPLICATE;

/**
 * Element 06 §Field mapping and §Failure outcomes as two tables: one row per accepted-checkout component the order keeps, one row
 * per way the content can be incomplete or ambiguous.
 *
 * <p>The mapping rows are the element's own instances — A a pick-up point for a consumer, B an address delivery with company
 * invoicing — plus the two crossed rows that prove the location kind and the invoicing flag are independent axes. Every row
 * asserts <em>every</em> order component, so a field that starts travelling by accident (a price, a seller, a checkout id) has
 * nowhere to hide: the last test pins the document's whole component list.
 *
 * <p>The refusal rows are RULE-4, RULE-6, RULE-7, RULE-9 and RULE-10 one row each, including the two states that are
 * <em>legal</em> everywhere else — {@code nip: null} and a pick-up point without an address — so a refusal is never widened by
 * accident.
 */
class OrderCompositionTest {

    @ParameterizedTest(name = "{0}")
    @MethodSource("theMappingRows")
    void mapsEveryComponentTheRowStates(OrderFixture.Row row) {
        Order order = row.order();

        assertThat(order.lines()).extracting(OrderLine::productNumber).containsExactlyElementsOf(row.productNumbers());
        assertThat(order.lines()).extracting(OrderLine::name).containsExactlyElementsOf(row.names());
        assertThat(order.lines()).extracting(OrderLine::quantity).containsExactlyElementsOf(row.quantities());
        assertThat(order.delivery().methodCode()).isEqualTo(row.deliveryMethodCode());
        assertThat(order.delivery().location().kind()).isEqualTo(row.locationKind());
        assertThat(order.delivery().location().pointId()).isEqualTo(row.pointId());
        assertThat(order.delivery().location().address()).isEqualTo(row.locationAddress());
        assertThat(order.payment().methodCode()).isEqualTo(row.paymentMethodCode());
        assertThat(order.invoicing().buyerName()).isEqualTo(row.buyerName());
        assertThat(order.invoicing().nip()).isEqualTo(row.nip());
        assertThat(order.invoicing().address()).isEqualTo(row.address());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("theRefusals")
    void refusesEveryIncompleteOrAmbiguousContent(OrderFixture.Refusal refusal) {
        assertThatThrownBy(refusal::compose)
                .isInstanceOfSatisfying(ShoppingException.class, refused -> {
                    assertThat(refused.error()).isEqualTo(refusal.error());
                    assertThat(refused.getMessage()).contains(refusal.path());
                });
    }

    @Test
    void placesTheInstantTheCompositionIsGiven() {
        Order order = OrderFixture.anOrderOf(OrderFixture.aFrozenCheckout(OrderFixture.aPickup(), OrderFixture.aConsumer()),
                OrderFixture.aRepricing(OrderFixture.aLine()), OrderFixture.PAY_DEFERRED, OrderFixture.LATER);

        assertThat(order.placedAt()).isEqualTo(OrderFixture.LATER);
    }

    @Test
    void holdsOneLinePerProductNumberWhateverOrderTheHandoverListedThemIn() {
        Order order = OrderFixture.anOrderOf(
                OrderFixture.aFrozenCheckout(OrderFixture.aPickup(), OrderFixture.aConsumer()),
                OrderFixture.theInstanceBLines(), OrderFixture.PAY_DEFERRED, OrderFixture.PLACED_AT);

        assertThat(order.lines()).extracting(OrderLine::productNumber)
                .containsExactly(OrderFixture.UGREEN, OrderFixture.X_WING);
    }

    @Test
    void carriesTheDocumentAndNothingElse() {
        assertThat(typesOf(Order.class)).containsExactly(String.class, Instant.class, List.class, OrderDelivery.class,
                OrderPayment.class, OrderInvoicing.class);
        assertThat(typesOf(OrderLine.class)).containsExactly(String.class, String.class, int.class);
        assertThat(typesOf(OrderDelivery.class)).containsExactly(String.class, OrderLocation.class);
        assertThat(typesOf(OrderLocation.class)).containsExactly(OrderLocation.Kind.class, String.class,
                Address.class);
        assertThat(typesOf(OrderPayment.class)).containsExactly(String.class);
        assertThat(typesOf(OrderInvoicing.class)).containsExactly(String.class, String.class, Address.class);
    }

    private static List<Class<?>> typesOf(Class<?> type) {
        return Stream.of(type.getRecordComponents()).map(RecordComponent::getType).toList();
    }

    static Stream<OrderFixture.Row> theMappingRows() {
        return OrderFixture.mappingRows();
    }

    static Stream<OrderFixture.Refusal> theRefusals() {
        return OrderFixture.refusals();
    }

    /** One mapping row: the accepted checkout, its re-priced content and the order every one of its components must become. */
    public static final class OrderFixture {

        public static final String X_WING = "75423";

        public static final String X_WING_NAME = "LEGO Star Wars SMART Play X-Wing Czerwona Piątka Luke'a 75423";

        public static final String UGREEN = "51200";

        public static final String UGREEN_NAME =
                "UGREEN Hub Adapter Stacja Revodok USB-C Do 3xUSB USB-C HDMI 4K 30Hz PD 100W";

        public static final String ALLEGRO_ONE_BOX = "ALLEGRO_ONE_BOX";

        public static final String COURIER = "COURIER";

        public static final String POINT_ID = "KRA01M";

        public static final String PAY_DEFERRED = "PAY_DEFERRED";

        public static final String BANK_TRANSFER = "BANK_TRANSFER";

        public static final String BUYER = "Firma Testowa Sp. z o.o.";

        public static final String NIP = "6761234567";

        public static final Instant PLACED_AT = Instant.parse("2026-11-26T15:52:31Z");

        public static final Instant LATER = Instant.parse("2026-11-26T16:10:52Z");

        public static final String CHECKOUT_ID = "CO-3f7a91c4";

        public static final String OTHER_CHECKOUT_ID = "CO-7e21b9a4";

        public static final String OTHER_BASKET_ID = "B-9c41";

        public static final Address ADDRESS = new Address("ul. Mineralna 5A", "Kraków", "30-001", "PL");

        public static final Address OTHER_ADDRESS =
                new Address("ul. Mineralna 5", "Kraków", "30-001", "PL");

        private static final String ORDER_HASH = "sha256:9f2c0a1b";

        private static final String ORDER_BODY = "{\"orderHash\":\"sha256:9f2c0a1b\"}";

        private static final String PAYMENT_ID = "PAY-2026-0001";

        private static final long REVISION = 7;

        private static final long PAID_TOTAL = 344750;

        private OrderFixture() {
        }

        /** Element 06 instance A: a pick-up point, a consumer, one line. */
        static Order anOrder() {
            return anOrderOf(aFrozenCheckout(aPickup(), aConsumer()), aRepricing(aLine()), PAY_DEFERRED, PLACED_AT);
        }

        static Order anOrderOf(CheckoutProcess frozen, Repricing repricing, String paymentMethod, Instant placedAt) {
            return OrderComposition.compose(frozen, repricing, aConfirmation(paymentMethod), placedAt);
        }

        /** One order as a stored document is read back: the hash it was minted with, never recomputed from this content. */
        static Order storedWith(String orderHash) {
            return new Order(orderHash, PLACED_AT, List.of(new OrderLine(X_WING, X_WING_NAME, 1)),
                    aDeliveryOf(aPickup(), aConsumer()), new OrderPayment(PAY_DEFERRED),
                    new OrderInvoicing("Jan Kowalski", null, ADDRESS));
        }

        static CheckoutProcess aFrozenCheckout(DeliveryChoice choice, Recipient recipient) {
            return aFrozenCheckout(CHECKOUT_ID, HandoverFixture.BASKET_ID, choice, recipient);
        }

        static CheckoutProcess aFrozenCheckout(String checkoutId, String basketId, DeliveryChoice choice,
                Recipient recipient) {
            CheckoutProcessEditor checkout = CheckoutProcessEditor.open(
                    HandoverFixture.aHandoverOf(basketId, REVISION), checkoutId);
            return confirmed(checkout, choice, recipient);
        }

        static CheckoutProcess aCheckoutWithoutADelivery() {
            CheckoutProcessEditor checkout = CheckoutProcessEditor.open(HandoverFixture.aHandover(REVISION), CHECKOUT_ID);
            checkout.saveRecipient(aConsumer());
            checkout.confirm(ORDER_HASH, ORDER_BODY, PLACED_AT, anAmount());
            return checkout.toSnapshot();
        }

        static CheckoutProcess aCheckoutWithoutARecipient(DeliveryChoice choice) {
            CheckoutProcessEditor checkout = CheckoutProcessEditor.open(HandoverFixture.aHandover(REVISION), CHECKOUT_ID);
            checkout.chooseDelivery(choice);
            checkout.confirm(ORDER_HASH, ORDER_BODY, PLACED_AT, anAmount());
            return checkout.toSnapshot();
        }

        private static CheckoutProcess confirmed(CheckoutProcessEditor checkout, DeliveryChoice choice,
                Recipient recipient) {
            checkout.chooseDelivery(choice);
            checkout.saveRecipient(recipient);
            checkout.confirm(ORDER_HASH, ORDER_BODY, PLACED_AT, anAmount());
            return checkout.toSnapshot();
        }

        static DeliveryChoice aPickup() {
            return aChoice(ALLEGRO_ONE_BOX, POINT_ID);
        }

        static DeliveryChoice aCourier() {
            return aCourierAt(ADDRESS);
        }

        static DeliveryChoice aCourierAt(Address address) {
            return new DeliveryChoice(COURIER, anAmount(), new DeliveryChoice.Location(null, address));
        }

        static DeliveryChoice aChoice(String methodCode, String pointId) {
            return new DeliveryChoice(methodCode, anAmount(), new DeliveryChoice.Location(pointId, null));
        }

        private static OrderDelivery aDeliveryOf(DeliveryChoice choice, Recipient recipient) {
            return choice.goesToAPoint()
                    ? new OrderDelivery(choice.methodCode(),
                            new OrderLocation(OrderLocation.Kind.PICKUP_POINT, choice.location().pointId(), null))
                    : new OrderDelivery(choice.methodCode(),
                            new OrderLocation(OrderLocation.Kind.ADDRESS, null, recipient.address()));
        }

        static Recipient aConsumer() {
            return aConsumerAt(ADDRESS);
        }

        static Recipient aConsumerAt(Address address) {
            return new Recipient("Jan Kowalski", "+48512345678", address, new Recipient.Invoicing(false, null, null));
        }

        static Recipient aNamedConsumer(String name) {
            return new Recipient(name, "+48512345678", ADDRESS, new Recipient.Invoicing(false, null, null));
        }

        static Recipient anInvoicedBuyer(String buyerName, String nip) {
            return new Recipient("Jan Kowalski", "+48512345678", ADDRESS,
                    new Recipient.Invoicing(true, buyerName, nip));
        }

        static PaymentConfirmation aConfirmation(String method) {
            return new PaymentConfirmation(PAYMENT_ID, method, anAmount());
        }

        static List<OrderLine> orderLines() {
            return List.of(new OrderLine(X_WING, X_WING_NAME, 1));
        }

        static Repricing aRepricing(RepricedLine... lines) {
            return new Repricing(List.of(lines), aTotals(), aDifference(), List.of());
        }

        /** Element 06 instance B's two lines, listed in the order a handover may list them: descending product number. */
        static Repricing theInstanceBLines() {
            return aRepricing(aLine(X_WING, X_WING_NAME, 3), aLine(UGREEN, UGREEN_NAME, 1));
        }

        /** The same two lines ascending, so only their order can differ from {@link #theInstanceBLines()}. */
        static Repricing theAscendingInstanceBLines() {
            return aRepricing(aLine(UGREEN, UGREEN_NAME, 1), aLine(X_WING, X_WING_NAME, 3));
        }

        static RepricedLine aLine() {
            return aLine(X_WING, X_WING_NAME, 1);
        }

        static RepricedLine aLine(String productNumber, String name, int quantity) {
            return new RepricedLine("OF-" + productNumber, productNumber, name, HandoverFixture.SELLER, quantity,
                    anAmount(), anAmount(), anAmount(), anAmount(), RepricedLine.State.repriced);
        }

        private static Totals aTotals() {
            return new Totals(anAmount(), anAmount(), anAmount(), anAmount());
        }

        private static Difference aDifference() {
            Difference.Movement same = new Difference.Movement(DifferenceDirection.same,
                    Money.zero(MoneyFixture.PLN));
            return new Difference(same, same, same);
        }

        private static Money anAmount() {
            return Money.zero(MoneyFixture.PLN);
        }

        static Stream<Row> mappingRows() {
            return Stream.of(
                    new Row("A — a pick-up point, a consumer, one line",
                            anOrder(),
                            List.of(X_WING), List.of(X_WING_NAME), List.of(1),
                            ALLEGRO_ONE_BOX, OrderLocation.Kind.PICKUP_POINT, POINT_ID, null,
                            PAY_DEFERRED, "Jan Kowalski", null, ADDRESS),
                    new Row("B — an address delivery, two lines, company invoicing",
                            anOrderOf(aFrozenCheckout(aCourier(), anInvoicedBuyer(BUYER, NIP)), theInstanceBLines(),
                                    BANK_TRANSFER, LATER),
                            List.of(UGREEN, X_WING), List.of(UGREEN_NAME, X_WING_NAME), List.of(1, 3),
                            COURIER, OrderLocation.Kind.ADDRESS, null, ADDRESS,
                            BANK_TRANSFER, BUYER, NIP, ADDRESS),
                    new Row("a pick-up point bought by a company",
                            anOrderOf(aFrozenCheckout(aPickup(), anInvoicedBuyer(BUYER, NIP)), aRepricing(aLine()),
                                    PAY_DEFERRED, PLACED_AT),
                            List.of(X_WING), List.of(X_WING_NAME), List.of(1),
                            ALLEGRO_ONE_BOX, OrderLocation.Kind.PICKUP_POINT, POINT_ID, null,
                            PAY_DEFERRED, BUYER, NIP, ADDRESS),
                    new Row("an address delivery for a consumer",
                            anOrderOf(aFrozenCheckout(aCourierAt(OTHER_ADDRESS), aConsumerAt(OTHER_ADDRESS)),
                                    aRepricing(aLine()), PAY_DEFERRED, PLACED_AT),
                            List.of(X_WING), List.of(X_WING_NAME), List.of(1),
                            COURIER, OrderLocation.Kind.ADDRESS, null, OTHER_ADDRESS,
                            PAY_DEFERRED, "Jan Kowalski", null, OTHER_ADDRESS));
        }

        /** One order per way element 06 RULE-1 says the canonical form can differ, each against {@link #anOrder()}. */
        static Stream<Variation> otherContents() {
            CheckoutProcess frozen = aFrozenCheckout(aPickup(), aConsumer());
            Repricing oneLine = aRepricing(aLine());
            return Stream.of(
                    new Variation("another instant", anOrderOf(frozen, oneLine, PAY_DEFERRED, LATER)),
                    new Variation("another product number", anOrderOf(frozen,
                            aRepricing(aLine("75424", X_WING_NAME, 1)), PAY_DEFERRED, PLACED_AT)),
                    new Variation("another name", anOrderOf(frozen,
                            aRepricing(aLine(X_WING, "another title", 1)), PAY_DEFERRED, PLACED_AT)),
                    new Variation("another quantity", anOrderOf(frozen,
                            aRepricing(aLine(X_WING, X_WING_NAME, 3)), PAY_DEFERRED, PLACED_AT)),
                    new Variation("a second line", anOrderOf(frozen,
                            aRepricing(aLine(), aLine(UGREEN, UGREEN_NAME, 1)), PAY_DEFERRED, PLACED_AT)),
                    new Variation("another delivery method code",
                            anOrderOf(aFrozenCheckout(aChoice(COURIER, POINT_ID), aConsumer()), oneLine, PAY_DEFERRED,
                                    PLACED_AT)),
                    new Variation("another location kind",
                            anOrderOf(aFrozenCheckout(aCourier(), aConsumer()), oneLine, PAY_DEFERRED, PLACED_AT)),
                    new Variation("another pick-up point",
                            anOrderOf(aFrozenCheckout(aChoice(ALLEGRO_ONE_BOX, "KRA02M"), aConsumer()), oneLine,
                                    PAY_DEFERRED, PLACED_AT)),
                    new Variation("another address component",
                            anOrderOf(aFrozenCheckout(aCourierAt(OTHER_ADDRESS), aConsumerAt(OTHER_ADDRESS)), oneLine,
                                    PAY_DEFERRED, PLACED_AT)),
                    new Variation("another payment method", anOrderOf(frozen, oneLine, BANK_TRANSFER, PLACED_AT)),
                    new Variation("another buyer name",
                            anOrderOf(aFrozenCheckout(aPickup(), aNamedConsumer("Anna Nowak")), oneLine, PAY_DEFERRED,
                                    PLACED_AT)),
                    new Variation("a tax id where there was none",
                            anOrderOf(aFrozenCheckout(aPickup(), anInvoicedBuyer("Jan Kowalski", NIP)), oneLine,
                                    PAY_DEFERRED, PLACED_AT)));
        }

        static Stream<Refusal> refusals() {
            return Stream.of(
                    new Refusal("no line at all", ORDER_INCOMPLETE, "lines",
                            () -> composeOf(aRepricing())),
                    new Refusal("a blank product number", ORDER_INCOMPLETE, "lines.productNumber",
                            () -> composeOf(aRepricing(aLine(" ", X_WING_NAME, 1)))),
                    new Refusal("a blank name", ORDER_INCOMPLETE, "lines.name",
                            () -> composeOf(aRepricing(aLine(X_WING, "", 1)))),
                    new Refusal("a quantity of zero", ORDER_INCOMPLETE, "lines.quantity",
                            () -> composeOf(aRepricing(aLine(X_WING, X_WING_NAME, 0)))),
                    new Refusal("a negative quantity", ORDER_INCOMPLETE, "lines.quantity",
                            () -> composeOf(aRepricing(aLine(X_WING, X_WING_NAME, -1)))),
                    new Refusal("two lines for one product number", ORDER_LINE_DUPLICATE, X_WING,
                            () -> composeOf(aRepricing(aLine(X_WING, X_WING_NAME, 1), aLine(X_WING, "title", 2)))),
                    new Refusal("no delivery chosen", ORDER_INCOMPLETE, "delivery",
                            () -> composeFrom(aCheckoutWithoutADelivery())),
                    new Refusal("no recipient for an address delivery", ORDER_INCOMPLETE,
                            "delivery.location.address",
                            () -> composeFrom(aCheckoutWithoutARecipient(aCourier()))),
                    new Refusal("no recipient to invoice", ORDER_INCOMPLETE, "invoicing",
                            () -> composeFrom(aCheckoutWithoutARecipient(aPickup()))),
                    new Refusal("a blank delivery method code", ORDER_INCOMPLETE, "delivery.methodCode",
                            () -> composeFrom(aFrozenCheckout(aChoice(" ", POINT_ID), aConsumer()))),
                    new Refusal("a blank pick-up point", ORDER_INCOMPLETE, "delivery.location.pointId",
                            () -> composeFrom(aFrozenCheckout(aChoice(ALLEGRO_ONE_BOX, " "), aConsumer()))),
                    new Refusal("an order delivery without a location", ORDER_INCOMPLETE, "delivery.location",
                            () -> new OrderDelivery(COURIER, null)),
                    new Refusal("a location without a kind", ORDER_INCOMPLETE, "delivery.location.kind",
                            () -> new OrderLocation(null, POINT_ID, null)),
                    new Refusal("a payment confirmation absent", ORDER_INCOMPLETE, "payment",
                            () -> OrderComposition.compose(aFrozenCheckout(aPickup(), aConsumer()),
                                    aRepricing(aLine()), null, PLACED_AT)),
                    new Refusal("a blank payment method", ORDER_INCOMPLETE, "payment.methodCode",
                            () -> new OrderPayment(" ")),
                    new Refusal("an order minted without content", ORDER_INCOMPLETE, "lines",
                            () -> Order.minted(PLACED_AT, null, null, null, null)),
                    new Refusal("an order minted without delivery and payment", ORDER_INCOMPLETE, "payment",
                            () -> Order.minted(PLACED_AT, orderLines(), null, null,
                                    new OrderInvoicing("Jan Kowalski", null, ADDRESS))),
                    new Refusal("a blank buyer name", ORDER_INCOMPLETE, "invoicing.buyerName",
                            () -> new OrderInvoicing(" ", null, ADDRESS)),
                    new Refusal("a blank tax id", ORDER_INCOMPLETE, "invoicing.nip",
                            () -> new OrderInvoicing(BUYER, " ", ADDRESS)),
                    new Refusal("a blank address component of an address delivery", ORDER_INCOMPLETE,
                            "delivery.location.address.street",
                            () -> composeFrom(aFrozenCheckout(aCourierAt(aBlankStreet()), aConsumerAt(aBlankStreet())))),
                    new Refusal("a blank invoicing address component", ORDER_INCOMPLETE,
                            "invoicing.address.city",
                            () -> composeFrom(aFrozenCheckout(aPickup(), aConsumerAt(aBlankCity())))),
                    new Refusal("a pick-up point carrying an address too", ORDER_INCOMPLETE,
                            "delivery.location.pointId",
                            () -> new OrderLocation(OrderLocation.Kind.PICKUP_POINT, POINT_ID, ADDRESS)),
                    new Refusal("an address carrying a point id too", ORDER_INCOMPLETE,
                            "delivery.location.address",
                            () -> new OrderLocation(OrderLocation.Kind.ADDRESS, POINT_ID, ADDRESS)),
                    new Refusal("a pick-up point without a point", ORDER_INCOMPLETE,
                            "delivery.location.pointId",
                            () -> new OrderLocation(OrderLocation.Kind.PICKUP_POINT, null, null)),
                    new Refusal("an address delivery without an address", ORDER_INCOMPLETE,
                            "delivery.location.address",
                            () -> new OrderLocation(OrderLocation.Kind.ADDRESS, null, null)));
        }

        private static Order composeOf(Repricing repricing) {
            return anOrderOf(aFrozenCheckout(aPickup(), aConsumer()), repricing, PAY_DEFERRED, PLACED_AT);
        }

        private static Order composeFrom(CheckoutProcess frozen) {
            return anOrderOf(frozen, aRepricing(aLine()), PAY_DEFERRED, PLACED_AT);
        }

        private static Address aBlankStreet() {
            return new Address(" ", "Kraków", "30-001", "PL");
        }

        private static Address aBlankCity() {
            return new Address("ul. Mineralna 5A", " ", "30-001", "PL");
        }

        /** One mapping row: the order the composition answers and the value every component of it must hold. */
        public record Row(
                String name,
                Order order,
                List<String> productNumbers,
                List<String> names,
                List<Integer> quantities,
                String deliveryMethodCode,
                OrderLocation.Kind locationKind,
                String pointId,
                Address locationAddress,
                String paymentMethodCode,
                String buyerName,
                String nip,
                Address address) {

            public Row {
                productNumbers = List.copyOf(productNumbers);
                names = List.copyOf(names);
                quantities = List.copyOf(quantities);
            }

            @Override
            public String toString() {
                return name;
            }
        }

        /** One refusal row: the content that must be refused and the code it must carry. */
        public record Refusal(String name, ShoppingException.Error error, String path, Executable composition) {

            void compose() throws Throwable {
                composition.execute();
            }

            @Override
            public String toString() {
                return name;
            }
        }

        /** One identity row: the order whose content differs and the way it differs. */
        public record Variation(String name, Order order) {

            @Override
            public String toString() {
                return name;
            }
        }
    }
}
