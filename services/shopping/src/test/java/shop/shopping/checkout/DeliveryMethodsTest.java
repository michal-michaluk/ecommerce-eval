package shop.shopping.checkout;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.mock.env.MockEnvironment;

import shop.shopping.delivery.DeliveryMethod;
import shop.shopping.delivery.DeliveryMethodKind;
import shop.shopping.money.Money;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Element 04's catalogue as configuration: the shipped block carries exactly {@code ALLEGRO_ONE_BOX} and {@code COURIER} in that
 * order (D47), both amounts arrive as stated and neither is derived (RULE-2, D32), {@code 0} is money (RULE-8), {@code kind} is
 * the configured one (RULE-3), the promise is the configured wording (RULE-6), the eligibility facts are declared and not judged
 * (RULE-5), a code that is unknown or switched off answers nothing rather than a default (RULE-7), and a key nobody stated is
 * refused instead of guessed.
 */
class DeliveryMethodsTest {

    private static final String ONE_BOX = "ALLEGRO_ONE_BOX";
    private static final String COURIER = "COURIER";
    private static final String PLN = "PLN";

    /** The shipped block itself, read from the module's main resources — never a test-resource file of the same name. */
    private static final Resource SHIPPED = new FileSystemResource("src/main/resources/application.yml");

    @Test
    void offersTheTwoShippedEntriesInConfiguredOrder() {
        assertThat(shipped().methods()).extracting(DeliveryMethod::code).containsExactly(ONE_BOX, COURIER);
    }

    @Test
    void keepsTheOrderTheDeploymentStates() {
        DeliveryMethods catalogue = configuredBy(THE_COURIER_FIRST);

        assertThat(catalogue.methods()).extracting(DeliveryMethod::code).containsExactly(COURIER, ONE_BOX);
    }

    @Test
    void statesTheOneBoxEntryAsConfigured() {
        DeliveryMethod oneBox = shipped().method(ONE_BOX).orElseThrow();

        assertThat(oneBox.kind()).isEqualTo(DeliveryMethodKind.point);
        assertThat(oneBox.name()).isEqualTo("Allegro Delivery");
        assertThat(oneBox.price()).isEqualTo(Money.zero(PLN));
        assertThat(oneBox.listPrice()).isEqualTo(new Money(10490, PLN));
        assertThat(oneBox.promise()).isEqualTo("dostawa jutro – kup do 17:50");
        assertThat(oneBox.eligibilityContent()).isEmpty();
        assertThat(oneBox.enabled()).isTrue();
    }

    @Test
    void statesTheCourierEntryAsConfigured() {
        DeliveryMethod courier = shipped().method(COURIER).orElseThrow();

        assertThat(courier.kind()).isEqualTo(DeliveryMethodKind.address);
        assertThat(courier.name()).isEqualTo("Kurier");
        assertThat(courier.price()).isEqualTo(new Money(14990, PLN));
        assertThat(courier.listPrice()).isNull();
        assertThat(courier.promise()).isEqualTo("dostawa 1–2 dni robocze");
        assertThat(courier.eligibilityContent()).isEmpty();
    }

    @Test
    void letsZeroBeAnAmountAndNotAnAbsence() {
        assertThat(shipped().method(ONE_BOX).orElseThrow().price().amount()).isZero();
    }

    @Test
    void answersNothingForACodeNobodyConfigures() {
        DeliveryMethods catalogue = shipped();

        assertThat(catalogue.method("PUNKT_ODBIORU")).isEmpty();
        assertThat(catalogue.method("")).isEmpty();
        assertThat(catalogue.method(null)).isEmpty();
    }

    @Test
    void hidesASwitchedOffEntryFromTheListAndFromItsOwnCode() {
        DeliveryMethods catalogue = configuredBy(THE_COURIER_SWITCHED_OFF);

        assertThat(catalogue.methods()).extracting(DeliveryMethod::code).containsExactly(ONE_BOX);
        assertThat(catalogue.method(COURIER)).isEmpty();
    }

    @Test
    void keepsBothStatedAmountsVerbatim() {
        DeliveryMethod chargedAboveItsStrike = configuredBy(THE_STRIKE_BELOW_THE_CHARGE).method(COURIER).orElseThrow();

        assertThat(chargedAboveItsStrike.price()).isEqualTo(new Money(10490, PLN));
        assertThat(chargedAboveItsStrike.listPrice()).isEqualTo(Money.zero(PLN));
    }

    @Test
    void declaresTheContentFactsItIsConfiguredWith() {
        assertThat(configuredBy(THE_ENTRY_WITH_A_CONTENT_FACT).method(COURIER).orElseThrow().eligibilityContent())
                .containsExactly("FRAGILE");
    }

    @Test
    void offersNothingWhenTheDeploymentStatesNoBlock() {
        assertThat(CheckoutConfiguration.catalogueOf(new CheckoutConfiguration.DeliveryMethodProperties(null))).isEmpty();
    }

    @Test
    void refusesAnEntryThatDoesNotStateItsSwitch() {
        assertThatThrownBy(() -> configuredBy(THE_ENTRY_WITHOUT_ITS_SWITCH))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining(COURIER)
                .hasMessageContaining("enabled");
    }

    @Test
    void refusesAnEntryThatDoesNotStateItsPrice() {
        assertThatThrownBy(() -> configuredBy(THE_ENTRY_WITHOUT_ITS_PRICE))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("price");
    }

    @Test
    void wiresTheConfiguredBlockIntoThePort() {
        new ApplicationContextRunner()
                .withUserConfiguration(CheckoutConfiguration.class)
                .withInitializer(context -> sourcesOf(yamlOf(THE_COURIER_SWITCHED_OFF))
                        .forEach(source -> context.getEnvironment().getPropertySources().addFirst(source)))
                .run(context -> assertThat(context.getBean(DeliveryMethods.class).methods())
                        .extracting(DeliveryMethod::code).containsExactly(ONE_BOX));
    }

    @Test
    void handsTheShippedBlockToThePort() {
        new ApplicationContextRunner()
                .withUserConfiguration(CheckoutConfiguration.class)
                .withInitializer(context -> sourcesOf(SHIPPED)
                        .forEach(source -> context.getEnvironment().getPropertySources().addFirst(source)))
                .run(context -> assertThat(context.getBean(DeliveryMethods.class).methods())
                        .extracting(DeliveryMethod::code).containsExactly(ONE_BOX, COURIER));
    }

    private static DeliveryMethods shipped() {
        return configuredBy(SHIPPED);
    }

    private static DeliveryMethods configuredBy(Resource resource) {
        return new ConfiguredDeliveryMethods(CheckoutConfiguration.catalogueOf(propertiesIn(resource)));
    }

    private static DeliveryMethods configuredBy(String yaml) {
        return configuredBy(yamlOf(yaml));
    }

    private static Resource yamlOf(String yaml) {
        return new ByteArrayResource(yaml.getBytes(StandardCharsets.UTF_8));
    }

    private static CheckoutConfiguration.DeliveryMethodProperties propertiesIn(Resource resource) {
        MockEnvironment environment = new MockEnvironment();
        sourcesOf(resource).forEach(source -> environment.getPropertySources().addLast(source));
        return Binder.get(environment)
                .bind("checkout.delivery", Bindable.of(CheckoutConfiguration.DeliveryMethodProperties.class))
                .get();
    }

    private static List<PropertySource<?>> sourcesOf(Resource resource) {
        try {
            return new YamlPropertySourceLoader().load("configured", resource);
        } catch (IOException unreadable) {
            throw new UncheckedIOException(unreadable);
        }
    }

    private static final String THE_COURIER_FIRST = """
            checkout:
              delivery:
                methods:
                  - code: COURIER
                    name: Kurier
                    kind: address
                    enabled: true
                    price: 14990
                    promise: dostawa 1–2 dni robocze
                  - code: ALLEGRO_ONE_BOX
                    name: Allegro Delivery
                    kind: point
                    enabled: true
                    price: 0
                    listPrice: 10490
                    promise: dostawa jutro – kup do 17:50
            """;

    private static final String THE_COURIER_SWITCHED_OFF = """
            checkout:
              delivery:
                methods:
                  - code: ALLEGRO_ONE_BOX
                    name: Allegro Delivery
                    kind: point
                    enabled: true
                    price: 0
                    listPrice: 10490
                    promise: dostawa jutro – kup do 17:50
                  - code: COURIER
                    name: Kurier
                    kind: address
                    enabled: false
                    price: 14990
                    promise: dostawa 1–2 dni robocze
            """;

    private static final String THE_STRIKE_BELOW_THE_CHARGE = """
            checkout:
              delivery:
                methods:
                  - code: COURIER
                    name: Kurier
                    kind: address
                    enabled: true
                    price: 10490
                    listPrice: 0
                    promise: dostawa 1–2 dni robocze
            """;

    private static final String THE_ENTRY_WITH_A_CONTENT_FACT = """
            checkout:
              delivery:
                methods:
                  - code: COURIER
                    name: Kurier
                    kind: address
                    enabled: true
                    price: 14990
                    promise: dostawa 1–2 dni robocze
                    eligibility:
                      content:
                        - FRAGILE
            """;

    private static final String THE_ENTRY_WITHOUT_ITS_SWITCH = """
            checkout:
              delivery:
                methods:
                  - code: COURIER
                    name: Kurier
                    kind: address
                    price: 14990
                    promise: dostawa 1–2 dni robocze
            """;

    private static final String THE_ENTRY_WITHOUT_ITS_PRICE = """
            checkout:
              delivery:
                methods:
                  - code: COURIER
                    name: Kurier
                    kind: address
                    enabled: true
                    promise: dostawa 1–2 dni robocze
            """;
}
