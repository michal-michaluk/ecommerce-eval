package shop.shopping.browsing;

import java.time.Clock;
import java.time.Duration;
import java.util.Objects;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import shop.shopping.delivery.DeliveryRates;

/**
 * Element 09 §Runtime and owner as this slice reads it: the blocks of the deployment this slice answers from, bound into one
 * properties record each — the {@code browsing.provider.*} block, element 12 RULE-4's probe switch and the delivery rate table — in
 * the shape {@code FulfilmentIntakeConfiguration} and {@code OfferSnapshotReadConfiguration} already have.
 *
 * <p>Three things are bound here and nowhere else: the {@code browsing.provider.*} block the three adapters read, element 12
 * RULE-4's probe switch, and the deployment's one delivery rate table. A wiring class is model to the executable architecture, so
 * a bean method returning the provider's HTTP client — or the client type of the Spring framework it is built from — would make the
 * slice's model depend on an adapter in the same package ({@code browsingModelDependencies}). The three adapters are therefore
 * {@code @Component}s that take the base URL from this block and build their one client each, while the two beans below return
 * model only.
 *
 * <p><strong>The base URL comes from configuration only</strong> (element 09 §Runtime and owner, D24): the manifests set
 * {@code BROWSING_PROVIDER_BASE_URL} to the {@code mock-provider} Service, and this repository states only the local stand-in.
 * A value with a trailing slash asks a second path, is answered {@code 404}, and would be read as an offer nobody sells over a
 * typo, so it is normalised once, here.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({BrowsingConfiguration.ProviderProperties.class,
        BrowsingConfiguration.EstimateProperties.class, BrowsingConfiguration.RateProperties.class})
class BrowsingConfiguration {

    /**
     * Element 12 RULE-4's probe switch, as the deployment states it: {@code true} while a caller's {@code confirm_at} may name the
     * instant the page quotes with, {@code false} in every deployment whose pages must show the clock's own date.
     *
     * @param clock the service's one clock, read when the probe is not honoured
     * @param settings the {@code browsing.estimate.*} block
     * @return the probe every offer page quotes with
     */
    @Bean
    EstimateProbe estimateProbe(Clock clock, EstimateProperties settings) {
        return new EstimateProbe(clock, settings.confirmAtProbe());
    }

    /**
     * What delivery costs the page quotes — the deployment's rate table, read key by key with {@link DeliveryRates#defaultRates()}
     * answering an absent one, exactly as the basket reads it: a page that quoted another amount than the basket charges would be two
     * prices for one delivery. The two keys are {@code basket.delivery.*} because that block is where this context states them; the
     * table is shared model and this slice only carries the amount it is handed (element 06).
     *
     * @param settings the {@code basket.delivery.*} block
     * @return what one shipment costs on the given channel
     */
    @Bean
    DeliveryRates deliveryRates(RateProperties settings) {
        DeliveryRates stated = DeliveryRates.defaultRates();
        return new DeliveryRates(
                settings.rate() == null ? stated.ratePerShipment() : settings.rate(),
                settings.freeWhenSmart() == null ? stated.freeWhenSmart() : settings.freeWhenSmart());
    }

    /**
     * The {@code browsing.provider.*} block as it binds.
     *
     * <p>{@code fault} is fault injection and not a setting of the provider: an absent key means {@link ProviderFault#none}, the
     * same way the basket's retired offer fixture read an absent fault (D38), while a key naming a fault nothing implements fails
     * where it binds instead of running as a healthy provider.
     *
     * <p>The two timeouts bound the one blocking call and are configuration, changed without a spec change — neither is a claimed
     * SLO, exactly as {@code checkout.fulfilment.*} states its own.
     *
     * @param baseUrl        the provider's base URL, the prefix of its four routes, its trailing slashes removed here
     * @param fault          how the provider is made to answer; absent means {@link ProviderFault#none}
     * @param connectTimeout how long the connection may take, {@code 2s} in the shipped block
     * @param readTimeout    how long the answer may take, {@code 5s} in the shipped block
     */
    @ConfigurationProperties("browsing.provider")
    record ProviderProperties(String baseUrl, ProviderFault fault, Duration connectTimeout, Duration readTimeout) {

        ProviderProperties {
            baseUrl = stated(baseUrl, "base-url").replaceAll("/+$", "");
            fault = fault == null ? ProviderFault.none : fault;
            Objects.requireNonNull(connectTimeout, "browsing.provider states no connect-timeout");
            Objects.requireNonNull(readTimeout, "browsing.provider states no read-timeout");
        }

        private static String stated(String value, String key) {
            if (value == null || value.isBlank()) {
                throw new IllegalArgumentException("browsing.provider states no " + key);
            }
            return value.strip();
        }
    }

    /**
     * Element 12 RULE-4's switch as the deployment states it. It is {@code false} in the shipped block, so a deployment that loses
     * the key answers the clock's date: a probe honoured by accident would publish an instant a caller chose.
     *
     * @param confirmAtProbe whether a caller's {@code confirm_at} names the instant the page quotes with
     */
    @ConfigurationProperties("browsing.estimate")
    record EstimateProperties(boolean confirmAtProbe) {
    }

    /**
     * The delivery rate table the deployment states — the same two keys the basket prices its shipments with ({@code basket.delivery.*},
     * element 04 §Parameters). Both components are boxed so that "the deployment stated no rate" is observable here instead of
     * arriving as {@code 0}, and each absent one is answered by {@link DeliveryRates#defaultRates()}: the capture's nine ninety-nine
     * a shipment, free on SMART. A block that named only one of them therefore cannot flip the other.
     *
     * @param rate          what one seller shipment costs, in fine units
     * @param freeWhenSmart whether the SMART channel frees delivery
     */
    @ConfigurationProperties("basket.delivery")
    record RateProperties(Long rate, Boolean freeWhenSmart) {
    }
}
