package shop.shopping.checkout;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import shop.shopping.HttpFixture;
import shop.shopping.customer.Contact;
import shop.shopping.customer.CustomerProfile;
import shop.shopping.delivery.MethodRequest;
import shop.shopping.delivery.MethodVerdicts;
import shop.shopping.offer.Availability;
import shop.shopping.offer.OfferSnapshot;
import shop.shopping.order.ArchivedBasket;
import shop.shopping.order.BasketArchive;
import shop.shopping.handover.Handover;
import shop.shopping.handover.HandoverFixture;
import shop.shopping.money.Money;
import shop.shopping.money.MoneyFixture;
import shop.shopping.error.ShoppingException;
import shop.shopping.money.Totals;
import shop.shopping.order.Intake;
import shop.shopping.order.Order;
import shop.shopping.order.OrderedOrder;
import shop.shopping.payment.PaymentConfirmation;
import shop.shopping.payment.PaymentRequest;

/**
 * Element 11's four routes over the slice's real collaborators, with the five outbound ports of this increment replaced by
 * recorders a test drives — the shape element 11 §"What the scenario proves" needs to reach every refusal a deployed service can
 * answer without a fault switch.
 *
 * <p><strong>Only the far side is faked.</strong> The aggregate, its persistence adapter, the catalogue, the guard, the re-pricing,
 * the composition and the policy are the production ones; the offer read, the payment confirmation, the fulfilment intake, the
 * basket archive and the CRM are this fixture's, because each is a port whose adapter either does not exist yet or would need a
 * cluster. The policy fake wraps element 09's own {@code FixtureDeliveryMethodsPolicy} instead of restating its rules, so only the
 * one thing a deployment configures — a per-method exclusion — is programmable here (element 09 §The fixture).
 *
 * <p>The answer a fake gives is per test and never shared: {@code test.no-static-mutable-state} forbids a static one, and the same
 * reason keeps a recorded call list on the instance.
 */
public class CheckoutApiFixture {

    public static final String BASKET_ID = HandoverFixture.BASKET_ID;

    public static final String CUSTOMER_ID = HandoverFixture.CUSTOMER_ID;

    public static final String ANOTHER_CUSTOMER = "C-43";

    public static final String BASKET_NOBODY_HANDED_OVER = "B-nothing";

    public static final String FIRST_OFFER = HandoverFixture.OFFER_ID;

    public static final String SECOND_OFFER = "OF-1002";

    public static final Instant READ_AT = Instant.parse("2026-11-26T10:00:00Z");

    public static final String PROCESSING_ID = "OP-2026-0002";

    public static final String FULFILMENT_STATE = "pending";

    public static final String PAYMENT = "PAY_DEFERRED";

    public static final long MOVED_PRICE = 101890;

    private CheckoutApiFixture() {
    }

    /** The route chain of the deployed service: the real filter chain, the real advice and the real controllers. */
    public static MockMvc routesOf(WebApplicationContext context) {
        return MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();
    }

    /**
     * The handover a basket composes after the catalogue moved: the same row priced anew, so its digest is a different content and the
     * checkout re-prices its held handover in place (element 03 RULE-7, D25, basket D66's pull before compose).
     *
     * @param revision the revision the basket composes at
     * @param price    what one unit costs now, in PLN fine units
     * @return the handover that price produces, its digest computed by the payload itself
     */
    public static Handover aHandoverAt(long revision, long price) {
        Money unit = new Money(price, MoneyFixture.PLN);
        Handover.Line line = new Handover.Line(HandoverFixture.OFFER_ID, HandoverFixture.SELLER, 1,
                Availability.available(), unit, Money.zero(MoneyFixture.PLN, Money.Kind.discount), unit);
        Totals totals = HandoverFixture.totalsOf(price, 0, HandoverFixture.DELIVERY);
        return new Handover(BASKET_ID, BASKET_ID, CUSTOMER_ID, MoneyFixture.PLN, revision, HandoverFixture.CREATED_AT,
                Handover.contentDigestOf(BASKET_ID, CUSTOMER_ID, List.of(line), totals), List.of(line), totals,
                HandoverFixture.aDeliveryEstimate());
    }

    /** The customer's own call — the subject is the {@code customerId} a checkout has to carry (element 11 §Ownership, D68). */
    public static MockHttpServletResponse asCustomer(MockMvc mvc, MockHttpServletRequestBuilder request) throws Exception {
        return HttpFixture.asCustomer(mvc, CUSTOMER_ID, request);
    }

    /**
     * The five outbound ports of this increment, one recording fake each.
     */
    @TestConfiguration
    public static class Ports {

        @Bean
        @Primary
        Offers offers() {
            return new Offers();
        }

        @Bean
        @Primary
        Payments payments() {
            return new Payments();
        }

        @Bean
        @Primary
        Fulfilment fulfilment() {
            return new Fulfilment();
        }

        @Bean
        @Primary
        Baskets baskets() {
            return new Baskets();
        }

        @Bean
        @Primary
        Crm crm() {
            return new Crm();
        }

        @Bean
        @Primary
        Policies policies() {
            return new Policies();
        }

        /**
         * Every fake back to the state a test starts from. The one reset a suite needs, because the classes that declare this
         * {@code @Import} share one cached context and therefore one set of fakes: a class that leaves a read failing, a price
         * moved or a method excluded would otherwise decide what the next class sees.
         */
        void forget() {
            offers().forget();
            policies().forget();
            payments().forget();
            fulfilment().forget();
            baskets().forget();
            crm().forget();
        }

        /** Element 14's read: the two shipped offers, each at a price a test can move (D31, element 08 B-1). */
        static class Offers implements OfferSnapshotRead {

            private final Map<String, Long> prices = new LinkedHashMap<>(Map.of(FIRST_OFFER, 99890L, SECOND_OFFER, 64990L));

            private final Map<String, String> names = Map.of(FIRST_OFFER, "LEGO Star Wars X-Wing", SECOND_OFFER,
                    "LEGO Sokół Millennium");

            private final Map<String, String> productNumbers = Map.of(FIRST_OFFER, "75423", SECOND_OFFER, "75375");

            private final List<List<String>> reads = new CopyOnWriteArrayList<>();

            private volatile boolean failing;

            @Override
            public List<OfferSnapshot> read(List<String> offerIds) {
                reads.add(List.copyOf(offerIds));
                return failing ? unreadable(offerIds) : answered(offerIds);
            }

            void sells(String offerId, long price) {
                prices.put(offerId, price);
            }

            /** A read that failed: every requested offer {@code unreadable}, no price, no identifiers (element 14 §Failure, D52). */
            void doesNotAnswer() {
                failing = true;
            }

            /** The shipped seeds, an answering read and no recorded call — the state every test starts from. */
            void forget() {
                prices.put(FIRST_OFFER, 99890L);
                prices.put(SECOND_OFFER, 64990L);
                failing = false;
                reads.clear();
            }

            private List<OfferSnapshot> answered(List<String> offerIds) {
                return offerIds.stream().filter(prices::containsKey).map(this::snapshotOf).toList();
            }

            private static List<OfferSnapshot> unreadable(List<String> offerIds) {
                return offerIds.stream()
                        .map(offerId -> new OfferSnapshot(offerId, null, null, null, null,
                                Availability.unreadable(), null))
                        .toList();
            }

            List<List<String>> reads() {
                return List.copyOf(reads);
            }

            private OfferSnapshot snapshotOf(String offerId) {
                long price = prices.get(offerId);
                return new OfferSnapshot(offerId, productNumbers.get(offerId), names.get(offerId),
                        new Money(price, MoneyFixture.PLN), Money.zero(MoneyFixture.PLN, Money.Kind.discount),
                        Availability.available(), READ_AT);
            }
        }

        /** Element 07's confirmation: an echo by default, and the three failures D28 and element 07 RULE-6 name. */
        static class Payments implements PaymentConfirmations {

            private final List<PaymentRequest> requests = new CopyOnWriteArrayList<>();

            private volatile Answer answer = Answer.confirmed;

            @Override
            public PaymentConfirmation confirm(PaymentRequest request) {
                requests.add(request);
                return switch (answer) {
                    case confirmed -> confirmationOf(request, request.amount());
                    case amountMismatch -> confirmationOf(request, request.amount() + 2000);
                    case declined -> throw new ShoppingException(ShoppingException.Error.PAYMENT_DECLINED);
                    case unavailable -> throw new ShoppingException(ShoppingException.Error.PAYMENT_UNAVAILABLE,
                            request.checkoutId());
                };
            }

            void forget() {
                answer = Answer.confirmed;
                requests.clear();
            }

            void answersAnotherAmount() {
                answer = Answer.amountMismatch;
            }

            void declines() {
                answer = Answer.declined;
            }

            void doesNotAnswer() {
                answer = Answer.unavailable;
            }

            List<PaymentRequest> requests() {
                return List.copyOf(requests);
            }

            private static PaymentConfirmation confirmationOf(PaymentRequest request, long amount) {
                return new PaymentConfirmation("PAY-9f21c7", PAYMENT, new Money(amount, request.currency()));
            }

            private enum Answer {
                confirmed,
                amountMismatch,
                declined,
                unavailable
            }
        }

        /** Element 12's intake: one acceptance, its replay, a definite refusal and an unknown outcome (D38). */
        static class Fulfilment implements OrderIntake {

            private final List<Order> handedOver = new CopyOnWriteArrayList<>();

            private volatile Answer answer = Answer.created;

            @Override
            public Intake accept(Order order) {
                handedOver.add(order);
                return switch (answer) {
                    case created -> new Intake(PROCESSING_ID, FULFILMENT_STATE, false);
                    case replayed -> new Intake(PROCESSING_ID, FULFILMENT_STATE, true);
                    case refused -> throw new ShoppingException(ShoppingException.Error.FULFILMENT_REFUSED,
                            "ORDER_INCOMPLETE", List.of("lines.name"));
                    case unavailable -> throw new ShoppingException(ShoppingException.Error.FULFILMENT_UNAVAILABLE,
                            "it answered 503");
                };
            }

            void forget() {
                answer = Answer.created;
                handedOver.clear();
            }

            void creates() {
                answer = Answer.created;
            }

            void replays() {
                answer = Answer.replayed;
            }

            void refuses() {
                answer = Answer.refused;
            }

            void doesNotAnswer() {
                answer = Answer.unavailable;
            }

            List<Order> handedOver() {
                return List.copyOf(handedOver);
            }

            private enum Answer {
                created,
                replayed,
                refused,
                unavailable
            }
        }

        /** Element 03 RULE-11's port: what {@code ordered} asked the basket slice to close (D23). */
        static class Baskets implements BasketArchive {

            private final List<ArchivedBasket> archived = new CopyOnWriteArrayList<>();

            @Override
            public boolean archive(ArchivedBasket basket) {
                archived.add(basket);
                return true;
            }

            void forget() {
                archived.clear();
            }

            List<ArchivedBasket> archived() {
                return List.copyOf(archived);
            }
        }

        /** Element 13's port: the contact write and the {@code ordered} report, or its one refusal (D11, D14). */
        static class Crm implements CustomerData {

            private final List<Contact> contacts = new CopyOnWriteArrayList<>();

            private final List<OrderedOrder> orders = new CopyOnWriteArrayList<>();

            private volatile CustomerProfile known = CustomerProfile.nobody();

            private volatile boolean answering = true;

            @Override
            public CustomerProfile getCustomerData(String customerId) {
                refuseWhenSilent("getCustomerData");
                return known;
            }

            @Override
            public void updateCustomerData(String customerId, Contact contact) {
                refuseWhenSilent("updateCustomerData");
                contacts.add(contact);
            }

            @Override
            public void ordered(String customerId, OrderedOrder order) {
                refuseWhenSilent("ordered");
                orders.add(order);
            }

            void forget() {
                answering = true;
                known = CustomerProfile.nobody();
                contacts.clear();
                orders.clear();
            }

            /** What the read answers — element 13 §Fixture adapter's {@code C-42} seed, or nothing at all. */
            void knows(CustomerProfile profile) {
                known = profile;
            }

            void doesNotAnswer() {
                answering = false;
            }

            List<Contact> contacts() {
                return List.copyOf(contacts);
            }

            List<OrderedOrder> orders() {
                return List.copyOf(orders);
            }

            private void refuseWhenSilent(String operation) {
                if (!answering) {
                    throw new ShoppingException(ShoppingException.Error.CRM_UNAVAILABLE, operation, "it did not answer");
                }
            }
        }

        /** Element 09's decision over element 09's own rule table, with the one thing a deployment configures made programmable. */
        static class Policies implements DeliveryMethodsPolicy {

            private volatile DeliveryMethodsPolicy delegate = new FixtureDeliveryMethodsPolicy(Map.of());

            @Override
            public MethodVerdicts decide(MethodRequest request) {
                return delegate.decide(request);
            }

            void excludes(String methodCode) {
                delegate = new FixtureDeliveryMethodsPolicy(Map.of(methodCode, "excluded:CONTENT_NOT_ELIGIBLE"));
            }

            void forget() {
                delegate = new FixtureDeliveryMethodsPolicy(Map.of());
            }
        }
    }
}
