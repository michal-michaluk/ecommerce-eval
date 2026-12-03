package shop.shopping.checkout;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.mock.env.MockEnvironment;

import shop.shopping.money.Money;
import shop.shopping.error.ShoppingException;
import shop.shopping.payment.PaymentConfirmation;
import shop.shopping.payment.PaymentRequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Element 07 as this increment has it: the same request answers the same confirmation in every run and every process (RULE-8),
 * {@code method} is configuration and never a code the slice hardcodes (Q-07-2), {@code amount} is echoed in the request's
 * currency so the caller's own fine-unit comparison has something exact to compare (D28), the three failures are three distinct
 * outcomes and never a fabricated answer (D46, DoD22a–c), and every defect — a blank method, a blank id, an undeclared fault, a
 * currency the fine unit cannot hold — is refused rather than accepted.
 */
class PaymentConfirmationTest {

    /** Element 03 instance B's re-priced total, and the DoD22c pair: {@code 166880} confirmed against {@code 164880}. */
    private static final long REPRICED_TOTAL = 344750;
    private static final long DOD22C_TOTAL = 164880;
    private static final long DOD22C_CONFIRMED = 166880;

    private static final String CHECKOUT = "CO-9f21c7";
    private static final String PAY_DEFERRED = "PAY_DEFERRED";
    private static final String PLN = "PLN";

    /** The shipped block itself, read from the module's main resources — never a test-resource file of the same name. */
    private static final Resource SHIPPED = new FileSystemResource("src/main/resources/application.yml");

    @Test
    void answersTheSameConfirmationForTheSameRequest() {
        PaymentConfirmations fixture = PaymentConfirmationFixture.aFixture("none");
        PaymentRequest request = PaymentConfirmationFixture.aRequest();

        assertThat(fixture.confirm(request)).isEqualTo(fixture.confirm(request));
    }

    @Test
    void answersTheSameConfirmationFromASecondFixture() {
        PaymentRequest request = PaymentConfirmationFixture.aRequest();

        assertThat(PaymentConfirmationFixture.aFixture("none").confirm(request))
                .isEqualTo(PaymentConfirmationFixture.aFixture("none").confirm(request));
    }

    @Test
    void derivesTheIdFromTheCheckoutAndNeverFromAClockOrARandomSource() {
        PaymentConfirmations fixture = PaymentConfirmationFixture.aFixture("none");
        String id = fixture.confirm(PaymentConfirmationFixture.aRequest()).id();

        assertThat(id).isNotBlank();
        assertThat(fixture.confirm(PaymentConfirmationFixture.aRequest(REPRICED_TOTAL + 5000)).id()).isEqualTo(id);
        assertThat(fixture.confirm(PaymentConfirmationFixture.aRequest("CO-1a2b3c", REPRICED_TOTAL)).id())
                .isNotEqualTo(id);
    }

    @Test
    void takesTheMethodFromConfiguration() {
        assertThat(PaymentConfirmationFixture.aFixture("PAY_CARD", "none")
                .confirm(PaymentConfirmationFixture.aRequest()).method()).isEqualTo("PAY_CARD");
        assertThat(PaymentConfirmationFixture.aFixture("none")
                .confirm(PaymentConfirmationFixture.aRequest()).method()).isEqualTo("PAY_DEFERRED");
    }

    @Test
    void echoesTheRequestedAmountInTheRequestsCurrency() {
        PaymentConfirmation confirmation = PaymentConfirmationFixture.aFixture("none")
                .confirm(PaymentConfirmationFixture.aRequest());

        assertThat(confirmation.amount()).isEqualTo(new Money(REPRICED_TOTAL, "PLN"));
        assertThat(confirmation.id()).startsWith("PAY-");
    }

    @Test
    void answersAnotherAmountWhenToldToSoTheComparisonHasSomethingToRefuse() {
        PaymentConfirmation confirmation = PaymentConfirmationFixture.aFixture("amount-mismatch")
                .confirm(PaymentConfirmationFixture.aRequest(DOD22C_TOTAL));

        assertThat(confirmation.amount()).isEqualTo(new Money(DOD22C_CONFIRMED, "PLN"));
        assertThat(confirmation.amount().amount() - DOD22C_TOTAL)
                .isEqualTo(FixturePaymentConfirmations.AMOUNT_MISMATCH_DELTA);
    }

    @Test
    void refusesToAnswerAnotherAmountWhenTheFineUnitCannotGrowThatMuch() {
        PaymentConfirmations fixture = PaymentConfirmationFixture.aFixture("amount-mismatch");

        assertThatThrownBy(() -> fixture.confirm(PaymentConfirmationFixture.aRequest(Long.MAX_VALUE - 1000)))
                .isInstanceOf(ShoppingException.class)
                .extracting(failure -> ((ShoppingException) failure).error())
                .isEqualTo(ShoppingException.Error.AMOUNT_OUT_OF_RANGE);
    }

    @Test
    void refusesToAnswerAtAllWhenTheServiceIsUnavailable() {
        PaymentConfirmations fixture = PaymentConfirmationFixture.aFixture("unavailable");

        assertThatThrownBy(() -> fixture.confirm(PaymentConfirmationFixture.aRequest()))
                .isInstanceOf(ShoppingException.class)
                .hasMessageContaining(CHECKOUT)
                .extracting(failure -> ((ShoppingException) failure).error())
                .isEqualTo(ShoppingException.Error.PAYMENT_UNAVAILABLE);
    }

    @Test
    void declinesWhenThePaymentDidNotHappen() {
        PaymentConfirmations fixture = PaymentConfirmationFixture.aFixture("declined");

        assertThatThrownBy(() -> fixture.confirm(PaymentConfirmationFixture.aRequest()))
                .isInstanceOf(ShoppingException.class)
                .extracting(failure -> ((ShoppingException) failure).error())
                .isEqualTo(ShoppingException.Error.PAYMENT_DECLINED);
    }

    @Test
    void keepsTheThreeFailuresThreeDistinctOutcomes() {
        assertThat(PaymentConfirmationFixture.errorOf("unavailable"))
                .isNotEqualTo(PaymentConfirmationFixture.errorOf("declined"));
        assertThat(PaymentConfirmationFixture.errorOf("unavailable"))
                .isNotEqualTo(ShoppingException.Error.PAYMENT_AMOUNT_MISMATCH);
        assertThat(PaymentConfirmationFixture.aFixture("amount-mismatch")
                .confirm(PaymentConfirmationFixture.aRequest(DOD22C_TOTAL)).amount())
                .isNotEqualTo(new Money(DOD22C_TOTAL, "PLN"));
    }

    @Test
    void refusesACurrencyTheFineUnitCannotHoldInsteadOfConvertingIt() {
        PaymentConfirmations fixture = PaymentConfirmationFixture.aFixture("none");

        assertThatThrownBy(() -> fixture.confirm(PaymentConfirmationFixture.aRequestInAPseudoCurrency()))
                .isInstanceOf(ShoppingException.class)
                .extracting(failure -> ((ShoppingException) failure).error())
                .isEqualTo(ShoppingException.Error.CURRENCY_UNSUPPORTED);
    }

    @Test
    void refusesToBeBuiltWithoutAMethodCode() {
        assertThatThrownBy(() -> PaymentConfirmationFixture.aFixtureOf("  ", "none"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("method-code");
        assertThatThrownBy(() -> PaymentConfirmationFixture.aFixtureOf(null, "none"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("method-code");
    }

    @Test
    void refusesAFaultNobodyDeclared() {
        assertThatThrownBy(() -> PaymentConfirmationFixture.aFixtureOf("PAY_DEFERRED", "timeout"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("timeout");
        assertThatThrownBy(() -> PaymentConfirmationFixture.aFixtureOf("PAY_DEFERRED", null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("checkout.payment");
    }

    @Test
    void refusesAConfirmationWithABlankIdOrMethod() {
        assertThatThrownBy(() -> PaymentConfirmationFixture.aConfirmation(" ", "PAY_DEFERRED"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("id");
        assertThatThrownBy(() -> PaymentConfirmationFixture.aConfirmation("PAY-1", ""))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("method");
    }

    @Test
    void refusesARequestThatNamesNoCheckoutAndNoCurrency() {
        assertThatThrownBy(() -> PaymentConfirmationFixture.aRequest(" ", REPRICED_TOTAL, "PLN"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("checkoutId");
        assertThatThrownBy(() -> PaymentConfirmationFixture.aRequest("CO-9f21c7", REPRICED_TOTAL, " "))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("currency");
    }

    @Test
    void bindsTheShippedBlockWithoutRewritingIt() {
        PaymentConfirmationConfiguration.PaymentProperties properties = Binder
                .get(PaymentConfirmationFixture.environmentOf(SHIPPED))
                .bind("checkout.payment", Bindable.of(PaymentConfirmationConfiguration.PaymentProperties.class))
                .get();

        assertThat(properties.methodCode()).isEqualTo("PAY_DEFERRED");
        assertThat(properties.fault()).isEqualTo("none");
    }

    @Test
    void handsTheShippedBlockToThePort() {
        new ApplicationContextRunner()
                .withUserConfiguration(PaymentConfirmationConfiguration.class)
                .withInitializer(context -> PaymentConfirmationFixture.sourcesOf(SHIPPED)
                        .forEach(source -> context.getEnvironment().getPropertySources().addFirst(source)))
                .run(context -> {
                    PaymentConfirmation confirmation = context.getBean(PaymentConfirmations.class)
                            .confirm(PaymentConfirmationFixture.aRequest());

                    assertThat(confirmation.method()).isEqualTo("PAY_DEFERRED");
                    assertThat(confirmation.amount()).isEqualTo(new Money(REPRICED_TOTAL, "PLN"));
                });
    }

    @Test
    void wiresTheConfiguredFaultIntoThePort() {
        new ApplicationContextRunner()
                .withUserConfiguration(PaymentConfirmationConfiguration.class)
                .withPropertyValues("checkout.payment.method-code=PAY_DEFERRED",
                        "checkout.payment.fault=declined")
                .run(context -> assertThatThrownBy(() -> context.getBean(PaymentConfirmations.class)
                        .confirm(PaymentConfirmationFixture.aRequest()))
                        .isInstanceOf(ShoppingException.class)
                        .extracting(failure -> ((ShoppingException) failure).error())
                        .isEqualTo(ShoppingException.Error.PAYMENT_DECLINED));
    }

    /**
     * Element 07's three value objects and its fixture as tests build them, so a test reads in the vocabulary of its own row —
     * a request for the re-priced total, a confirmation with a blank method, a fixture told to decline.
     */
    public static final class PaymentConfirmationFixture {

        private PaymentConfirmationFixture() {
        }

        public static PaymentRequest aRequest() {
            return aRequest(REPRICED_TOTAL);
        }

        public static PaymentRequest aRequest(long amount) {
            return aRequest(CHECKOUT, amount, PLN);
        }

        public static PaymentRequest aRequest(String checkoutId, long amount) {
            return aRequest(checkoutId, amount, PLN);
        }

        public static PaymentRequest aRequest(String checkoutId, long amount, String currency) {
            return new PaymentRequest(checkoutId, amount, currency);
        }

        public static PaymentRequest aRequestInAPseudoCurrency() {
            return aRequest(CHECKOUT, REPRICED_TOTAL, "XXX");
        }

        public static PaymentConfirmation aConfirmation(String id, String method) {
            return new PaymentConfirmation(id, method, new Money(REPRICED_TOTAL, PLN));
        }

        public static PaymentConfirmations aFixture(String fault) {
            return aFixture(PAY_DEFERRED, fault);
        }

        public static PaymentConfirmations aFixture(String methodCode, String fault) {
            return new FixturePaymentConfirmations(methodCode, fault);
        }

        public static FixturePaymentConfirmations aFixtureOf(String methodCode, String fault) {
            return new FixturePaymentConfirmations(methodCode, fault);
        }

        public static ShoppingException.Error errorOf(String fault) {
            try {
                aFixture(fault).confirm(aRequest());
            } catch (ShoppingException refusal) {
                return refusal.error();
            }
            throw new AssertionError("the fixture answered instead of refusing " + fault);
        }

        public static List<PropertySource<?>> sourcesOf(Resource resource) {
            try {
                return new YamlPropertySourceLoader().load("configured", resource);
            } catch (IOException unreadable) {
                throw new UncheckedIOException(unreadable);
            }
        }

        public static MockEnvironment environmentOf(Resource resource) {
            MockEnvironment environment = new MockEnvironment();
            sourcesOf(resource).forEach(source -> environment.getPropertySources().addLast(source));
            return environment;
        }
    }
}
