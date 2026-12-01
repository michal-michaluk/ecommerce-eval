package shop.shopping.checkout;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.RecordComponent;
import java.time.Instant;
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

import shop.shopping.customer.Address;
import shop.shopping.customer.Contact;
import shop.shopping.customer.CustomerProfile;
import shop.shopping.customer.OrderHistoryEntry;
import shop.shopping.money.Money;
import shop.shopping.error.ShoppingException;
import shop.shopping.order.OrderedLine;
import shop.shopping.order.OrderedOrder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;

/**
 * Element 13 as this increment has it: the two seeded customers with the address as four components (D40), a customer the CRM
 * knows nobody answered as an empty profile rather than an error, the {@code unavailable} fault raising the port's one refusal on
 * all three operations (D46), a contact that cannot carry the invoicing half (D12), an order report carrying the four named parts
 * and one money value (Q18), and a write that is observable so "it was written" and "it was not" are both testable — while no
 * refusal ever escapes to a checkout that keeps going (D14).
 */
class CustomerDataTest {

    private static final Instant NOW = Instant.parse("2026-11-30T10:00:00Z");

    private static final String NOBODY_SEEDED = "C-99";
    private static final String ORDER_HASH = "sha256:5f1c0d2a7b";
    private static final String PROCESSING_ID = "PR-7d21";
    private static final String PLN = "PLN";

    /** The shipped block itself, read from the module's main resources — never a test-resource file of the same name. */
    private static final Resource SHIPPED = new FileSystemResource("src/main/resources/application.yml");

    @Test
    void answersTheSeededCustomerWithAFourComponentAddressAndAnEmptyHistory() {
        CustomerProfile profile = CustomerDataFixture.aFixture("none")
                .getCustomerData(FixtureCustomerData.A_KNOWN_CUSTOMER);

        assertThat(profile).isEqualTo(CustomerDataFixture.theKnownCustomer());
        assertThat(profile.address()).isEqualTo(CustomerDataFixture.theAddress());
        assertThat(profile.orderHistory()).isEmpty();
    }

    @Test
    void answersTheCustomerTheCrmKnowsNobodyWithNothingAtAll() {
        CustomerProfile profile = CustomerDataFixture.aFixture("none")
                .getCustomerData(FixtureCustomerData.A_CUSTOMER_NOBODY_KNOWS);

        assertThat(profile).isEqualTo(CustomerProfile.nobody());
        assertThat(profile.name()).isNull();
        assertThat(profile.phone()).isNull();
        assertThat(profile.address()).isNull();
        assertThat(profile.orderHistory()).isEmpty();
    }

    @Test
    void answersNobodyForAnUnknownCustomerInsteadOfRaising() {
        FixtureCustomerData crm = CustomerDataFixture.aFixture("none");

        assertThatCode(() -> crm.getCustomerData(NOBODY_SEEDED)).doesNotThrowAnyException();
        assertThat(crm.getCustomerData(NOBODY_SEEDED)).isEqualTo(CustomerProfile.nobody());
    }

    @Test
    void raisesTheOneRefusalOnEveryOperationWhenTheCrmDoesNotAnswer() {
        FixtureCustomerData crm = CustomerDataFixture.aFixture("unavailable");

        assertThatThrownBy(() -> crm.getCustomerData(FixtureCustomerData.A_KNOWN_CUSTOMER))
                .isInstanceOf(ShoppingException.class)
                .hasFieldOrPropertyWithValue("error", ShoppingException.Error.CRM_UNAVAILABLE);
        assertThatThrownBy(() -> crm.updateCustomerData(FixtureCustomerData.A_KNOWN_CUSTOMER,
                CustomerDataFixture.aContact()))
                .isInstanceOf(ShoppingException.class)
                .hasFieldOrPropertyWithValue("error", ShoppingException.Error.CRM_UNAVAILABLE);
        assertThatThrownBy(() -> crm.ordered(FixtureCustomerData.A_KNOWN_CUSTOMER, CustomerDataFixture.anOrderedOrder()))
                .isInstanceOf(ShoppingException.class)
                .hasFieldOrPropertyWithValue("error", ShoppingException.Error.CRM_UNAVAILABLE);
    }

    @Test
    void namesTheOperationAndTheCustomerInTheRefusalWithoutReachingTheWire() {
        FixtureCustomerData crm = CustomerDataFixture.aFixture("unavailable");

        ShoppingException refusal = CustomerDataFixture.theRefusalOf(crm, FixtureCustomerData.A_KNOWN_CUSTOMER);

        assertThat(refusal.error()).isEqualTo(ShoppingException.Error.CRM_UNAVAILABLE);
        assertThat(refusal.details()).containsExactly("getCustomerData", FixtureCustomerData.A_KNOWN_CUSTOMER);
    }

    @Test
    void keepsTheInvoicingHalfOffTheContactSoNoNipCanBeWrittenToACustomerRecord() {
        assertThat(Contact.class.getRecordComponents())
                .extracting(RecordComponent::getName)
                .containsExactly("name", "phone", "address");
    }

    @Test
    void keepsNoMoneyInTheProfileOrItsHistory() {
        assertThat(CustomerProfile.class.getRecordComponents())
                .extracting(RecordComponent::getName)
                .containsExactly("name", "phone", "address", "orderHistory");
        assertThat(OrderHistoryEntry.class.getRecordComponents())
                .extracting(RecordComponent::getName)
                .containsExactly("placedAt", "orderHash", "state");
        assertThat(OrderHistoryEntry.class.getRecordComponents())
                .extracting(RecordComponent::getType)
                .doesNotContain(Money.class);
    }

    @Test
    void reportsTheFourNamedPartsAndTheOneMoneyValueThatCrossesToTheCrm() {
        FixtureCustomerData crm = CustomerDataFixture.aFixture("none");

        crm.ordered(FixtureCustomerData.A_KNOWN_CUSTOMER, CustomerDataFixture.anOrderedOrder());

        assertThat(crm.reports()).containsExactly(new FixtureCustomerData.Report(
                FixtureCustomerData.A_KNOWN_CUSTOMER, CustomerDataFixture.anOrderedOrder()));
        assertThat(OrderedOrder.class.getRecordComponents())
                .extracting(RecordComponent::getName)
                .containsExactly("orderHash", "placedAt", "processingId", "lines", "total");
        assertThat(CustomerDataFixture.anOrderedOrder().total()).isEqualTo(new Money(166880, PLN));
        assertThat(CustomerDataFixture.anOrderedOrder().lines())
                .containsExactly(new OrderedLine("75423", 1), new OrderedLine("75375", 2));
    }

    @Test
    void statesOneMoneyValueAndLineFactsWithoutPrices() {
        assertThat(OrderedLine.class.getRecordComponents())
                .extracting(RecordComponent::getName)
                .containsExactly("productNumber", "quantity");
        assertThat(OrderedOrder.class.getRecordComponents())
                .extracting(RecordComponent::getType)
                .filteredOn(type -> type == Money.class)
                .hasSize(1);
    }

    @Test
    void recordsAWriteSoASaveIsObservable() {
        FixtureCustomerData crm = CustomerDataFixture.aFixture("none");

        crm.updateCustomerData(FixtureCustomerData.A_KNOWN_CUSTOMER, CustomerDataFixture.aContact());

        assertThat(crm.updates()).containsExactly(new FixtureCustomerData.Update(
                FixtureCustomerData.A_KNOWN_CUSTOMER, CustomerDataFixture.aContact()));
    }

    @Test
    void recordsNothingWhenTheCrmDoesNotAnswer() {
        FixtureCustomerData crm = CustomerDataFixture.aFixture("unavailable");

        assertThatThrownBy(() -> crm.updateCustomerData(FixtureCustomerData.A_KNOWN_CUSTOMER,
                CustomerDataFixture.aContact())).isInstanceOf(ShoppingException.class);
        assertThatThrownBy(() -> crm.ordered(FixtureCustomerData.A_KNOWN_CUSTOMER, CustomerDataFixture.anOrderedOrder()))
                .isInstanceOf(ShoppingException.class);
        assertThat(crm.updates()).isEmpty();
        assertThat(crm.reports()).isEmpty();
    }

    @Test
    void refusesAnOperationThatNamesNoCustomer() {
        FixtureCustomerData crm = CustomerDataFixture.aFixture("none");

        assertThatThrownBy(() -> crm.ordered(" ", CustomerDataFixture.anOrderedOrder()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("ordered");
    }

    @Test
    void refusesAValueThatStatesNothing() {
        assertThatThrownBy(CustomerDataFixture::aContactWithoutAName)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("name");
        assertThatThrownBy(CustomerDataFixture::anAddressWithoutACity)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("city");
        assertThatThrownBy(CustomerDataFixture::anOrderedOrderWithADiscountTotal)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("total");
    }

    @Test
    void refusesAFaultNobodyDeclared() {
        assertThatThrownBy(() -> CustomerDataFixture.aFixture("timeout"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("timeout");
        assertThatThrownBy(() -> CustomerDataFixture.aFixture(null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("checkout.crm");
    }

    @Test
    void bindsTheShippedBlockWithoutRewritingIt() {
        CustomerDataConfiguration.CrmProperties properties = Binder
                .get(CustomerDataFixture.environmentOf(SHIPPED))
                .bind("checkout.crm", Bindable.of(CustomerDataConfiguration.CrmProperties.class))
                .get();

        assertThat(properties.fault()).isEqualTo("none");
    }

    @Test
    void wiresTheConfiguredFaultIntoThePort() {
        new ApplicationContextRunner()
                .withUserConfiguration(CustomerDataConfiguration.class)
                .withPropertyValues("checkout.crm.fault=unavailable")
                .run(context -> assertThatThrownBy(() -> context.getBean(CustomerData.class)
                        .getCustomerData(FixtureCustomerData.A_KNOWN_CUSTOMER))
                        .isInstanceOf(ShoppingException.class)
                        .hasFieldOrPropertyWithValue("error", ShoppingException.Error.CRM_UNAVAILABLE));
    }

    /**
     * Element 13's value shapes and its fixture as tests build them, so every assertion reads in the vocabulary of its own row: the
     * seeded customer, the contact block, the order report, and the four defects a test refuses.
     */
    public static final class CustomerDataFixture {

        private CustomerDataFixture() {
        }

        public static FixtureCustomerData aFixture(String fault) {
            return new FixtureCustomerData(fault);
        }

        public static CustomerProfile theKnownCustomer() {
            return new CustomerProfile("Celina Klient", "+48504773082",
                    new Address("Żwirki i Wigury 7/9", "Wrocław", "54-621", "PL"), List.of());
        }

        public static Contact aContact() {
            return new Contact("Celina Klient", "+48504773082",
                    new Address("Żwirki i Wigury 7/9", "Wrocław", "54-621", "PL"));
        }

        public static OrderedOrder anOrderedOrder() {
            return new OrderedOrder(ORDER_HASH, NOW, PROCESSING_ID, List.of(
                    new OrderedLine("75423", 1), new OrderedLine("75375", 2)), new Money(166880, PLN));
        }

        public static ShoppingException theRefusalOf(FixtureCustomerData crm, String customerId) {
            return (ShoppingException) catchThrowable(() -> crm.getCustomerData(customerId));
        }

        public static Contact aContactWithoutAName() {
            return new Contact(" ", "+48504773082", theAddress());
        }

        public static Address anAddressWithoutACity() {
            return new Address("Żwirki i Wigury 7/9", null, "54-621", "PL");
        }

        public static OrderedOrder anOrderedOrderWithADiscountTotal() {
            return new OrderedOrder(ORDER_HASH, NOW, PROCESSING_ID, List.of(new OrderedLine("75423", 1)),
                    new Money(2000, PLN, Money.Kind.discount));
        }

        public static Address theAddress() {
            return new Address("Żwirki i Wigury 7/9", "Wrocław", "54-621", "PL");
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
