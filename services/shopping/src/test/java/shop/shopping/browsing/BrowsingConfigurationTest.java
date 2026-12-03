package shop.shopping.browsing;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Duration;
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

import shop.shopping.delivery.DeliveryRates;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Element 09 §Runtime and owner as the deployment states it: {@code browsing.provider.*} bound into the one record the three
 * adapters read, with the shipped block proven rather than assumed — and the service's one delivery rate table, which this
 * class binds for the basket too.
 *
 * <p>Two facts are the whole point of the provider block: the base URL arrives from configuration (the manifests set
 * {@code BROWSING_PROVIDER_BASE_URL}, and this repository ships only the local stand-in) and {@code fault} names a profile this
 * slice implements, so a word nothing implements stops the pod instead of reading as a healthy provider.
 *
 * <p>The rate table is here because it is bound here once for the whole service (element 04 §Parameters): an absent key is
 * answered key by key with {@link DeliveryRates#defaultRates()}, so a block that names only one of the two cannot set the other
 * one to zero — delivery is never given away by a half-stated block.
 */
class BrowsingConfigurationTest {

    /** The shipped block itself, read from the module's main resources — never a test-resource file of the same name. */
    private static final Resource SHIPPED = new FileSystemResource("src/main/resources/application.yml");

    @Test
    void bindsTheShippedBlockWithoutRewritingIt() {
        BrowsingConfiguration.ProviderProperties properties = bound(environmentOf(SHIPPED));

        assertThat(properties.baseUrl()).isEqualTo("http://127.0.0.1:8090");
        assertThat(properties.fault()).isEqualTo(ProviderFault.none);
        assertThat(properties.connectTimeout()).isEqualTo(Duration.ofSeconds(2));
        assertThat(properties.readTimeout()).isEqualTo(Duration.ofSeconds(5));
    }

    @Test
    void bindsTheMovedPriceProfileFromTheConfiguredWord() {
        MockEnvironment environment = environmentOf(SHIPPED);
        environment.setProperty("browsing.provider.fault", "price-changed");

        assertThat(bound(environment).fault()).isEqualTo(ProviderFault.priceChanged);
    }

    @Test
    void readsAnAbsentFaultAsNoFaultAtAll() {
        assertThat(ProviderFixture.settings(ProviderFault.none).fault()).isEqualTo(ProviderFault.none);
        assertThat(ProviderFixture.settings(ProviderFixture.BASE_URL, null).fault()).isEqualTo(ProviderFault.none);
    }

    @Test
    void normalisesABaseUrlThatEndsInASlash() {
        assertThat(ProviderFixture.settings("http://provider.test//", ProviderFault.none).baseUrl())
                .isEqualTo("http://provider.test");
    }

    @Test
    void refusesABlockThatStatesNoBaseUrl() {
        new ApplicationContextRunner()
                .withUserConfiguration(BrowsingConfiguration.class)
                .withPropertyValues("browsing.provider.fault=none", "browsing.provider.connect-timeout=2s",
                        "browsing.provider.read-timeout=5s")
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void refusesAFaultNothingImplements() {
        new ApplicationContextRunner()
                .withUserConfiguration(BrowsingConfiguration.class)
                .withPropertyValues("browsing.provider.base-url=http://provider.test",
                        "browsing.provider.fault=timeout", "browsing.provider.connect-timeout=2s",
                        "browsing.provider.read-timeout=5s")
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void chargesTheRateTheShippedBlockStates() {
        assertThat(rates(environmentOf(SHIPPED))).isEqualTo(new DeliveryRates(9_990, true));
    }

    @Test
    void answersTheStatedRateForABlockThatOmitsWhetherSmartIsFree() {
        MockEnvironment environment = environmentOf(SHIPPED);
        environment.setProperty("basket.delivery.rate", "12340");
        environment.setProperty("basket.delivery.free-when-smart", "");

        assertThat(rates(environment))
                .isEqualTo(new DeliveryRates(12_340, DeliveryRates.defaultRates().freeWhenSmart()));
    }

    @Test
    void keepsTheSmartRuleForABlockThatOmitsTheRate() {
        MockEnvironment environment = environmentOf(SHIPPED);
        environment.setProperty("basket.delivery.rate", "");
        environment.setProperty("basket.delivery.free-when-smart", "true");

        assertThat(rates(environment))
                .isEqualTo(new DeliveryRates(DeliveryRates.defaultRates().ratePerShipment(), true));
    }

    @Test
    void answersTheWholeDefaultForAnAbsentBlock() {
        assertThat(rates(new MockEnvironment())).isEqualTo(DeliveryRates.defaultRates());
    }

    private static DeliveryRates rates(MockEnvironment environment) {
        BrowsingConfiguration.RateProperties settings = Binder.get(environment)
                .bind("basket.delivery", Bindable.of(BrowsingConfiguration.RateProperties.class))
                .orElse(new BrowsingConfiguration.RateProperties(null, null));
        return new BrowsingConfiguration().deliveryRates(settings);
    }

    private static BrowsingConfiguration.ProviderProperties bound(MockEnvironment environment) {
        return Binder.get(environment)
                .bind("browsing.provider", Bindable.of(BrowsingConfiguration.ProviderProperties.class))
                .get();
    }

    private static MockEnvironment environmentOf(Resource resource) {
        MockEnvironment environment = new MockEnvironment();
        sourcesOf(resource).forEach(source -> environment.getPropertySources().addLast(source));
        return environment;
    }

    private static List<PropertySource<?>> sourcesOf(Resource resource) {
        try {
            return new YamlPropertySourceLoader().load("configured", resource);
        } catch (IOException unreadable) {
            throw new UncheckedIOException(unreadable);
        }
    }
}
