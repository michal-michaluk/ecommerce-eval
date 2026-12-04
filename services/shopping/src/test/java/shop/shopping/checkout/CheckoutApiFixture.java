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
import java.util.Optional;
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
import shop.shopping.offer.ItemAvailability;
import shop.shopping.offer.OfferContentFixture;
import shop.shopping.offer.OfferContent;
import shop.shopping.offer.OfferContentRead;
import shop.shopping.offer.OfferPrice;
import shop.shopping.offer.OfferUnreadable;
import shop.shopping.offer.OfferVariants;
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

    public static MockMvc routesOf(WebApplicationContext context) {
        return MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();
    }

    public static Handover aHandoverAt(long revision, long price) {
        Money unit = new Money(price, MoneyFixture.PLN);
        Handover.Line line = new Handover.Line(HandoverFixture.OFFER_ID, HandoverFixture.SELLER, 1,
                Availability.available(), unit, Money.zero(MoneyFixture.PLN, Money.Kind.discount), unit);
        Totals totals = HandoverFixture.totalsOf(price, 0, HandoverFixture.DELIVERY);
        return new Handover(BASKET_ID, BASKET_ID, CUSTOMER_ID, MoneyFixture.PLN, revision, HandoverFixture.CREATED_AT,
                Handover.contentDigestOf(BASKET_ID, CUSTOMER_ID, List.of(line), totals), List.of(line), totals,
                HandoverFixture.aDeliveryEstimate());
    }

    public static MockHttpServletResponse asCustomer(MockMvc mvc, MockHttpServletRequestBuilder request) throws Exception {
        return HttpFixture.asCustomer(mvc, CUSTOMER_ID, request);
    }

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

        void forget() {
            offers().forget();
            policies().forget();
            payments().forget();
            fulfilment().forget();
            baskets().forget();
            crm().forget();
        }

        static class Offers implements OfferContentRead {

            private final Map<String, Long> prices = new LinkedHashMap<>(Map.of(FIRST_OFFER, 99890L, SECOND_OFFER, 64990L));

            private final Map<String, String> names = Map.of(FIRST_OFFER, "LEGO Star Wars X-Wing", SECOND_OFFER,
                    "LEGO Sokół Millennium");

            private volatile boolean failing;

            @Override
            public Optional<OfferContent> read(String offerNumber) {
                if (failing) {
                    throw new OfferUnreadable(OfferUnreadable.Reason.unanswered,
                            "the provider never answers GET /offers/" + offerNumber);
                }
                return Optional.ofNullable(prices.get(offerNumber)).map(price -> contentOf(offerNumber, price));
            }

            void sells(String offerId, long price) {
                prices.put(offerId, price);
            }

            void doesNotAnswer() {
                failing = true;
            }

            void forget() {
                prices.put(FIRST_OFFER, 99890L);
                prices.put(SECOND_OFFER, 64990L);
                failing = false;
            }

            private OfferContent contentOf(String offerNumber, long price) {
                return new OfferContent(OfferContentFixture.aSparseIdentity(offerNumber, names.get(offerNumber)),
                        OfferVariants.singleVariant(), new OfferPrice(new Money(price, MoneyFixture.PLN), null, null),
                        ItemAvailability.available, null, null, null, List.of(), List.of(), null, null, null, null,
                        null);
            }
        }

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
