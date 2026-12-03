package shop.shopping.browsing;

import java.time.Duration;
import java.util.Objects;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Element 09 §Runtime and owner as this slice reads it: the {@code browsing.provider.*} block of the deployment bound into one
 * properties record, in the shape {@code FulfilmentIntakeConfiguration} and {@code OfferSnapshotReadConfiguration} already have.
 *
 * <p>There is no {@code @Bean} method here on purpose. A wiring class is model to the executable architecture, so a bean method
 * returning the provider's HTTP client — or the client type of the Spring framework it is built from — would make the slice's
 * model depend on an adapter in the same package ({@code browsingModelDependencies}). The three adapters are therefore
 * {@code @Component}s that take the base URL from this block and build their one client each, and this class is the one place the
 * four keys are bound.
 *
 * <p><strong>The base URL comes from configuration only</strong> (element 09 §Runtime and owner, D24): the manifests set
 * {@code BROWSING_PROVIDER_BASE_URL} to the {@code mock-provider} Service, and this repository states only the local stand-in.
 * A value with a trailing slash asks a second path, is answered {@code 404}, and would be read as an offer nobody sells over a
 * typo, so it is normalised once, here.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(BrowsingConfiguration.ProviderProperties.class)
class BrowsingConfiguration {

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
}
