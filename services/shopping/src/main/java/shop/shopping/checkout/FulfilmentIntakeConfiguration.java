package shop.shopping.checkout;

import java.time.Duration;
import java.util.Objects;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Element 12's wiring, in the shape {@link PaymentConfirmationConfiguration} and {@link OfferSnapshotReadConfiguration} already
 * have: the deployment's {@code checkout.fulfilment.*} block binds into a {@code @ConfigurationProperties} record and the adapter
 * reads it, so no model type of this slice carries a framework annotation (D3, D46).
 *
 * <p>There is no {@code @Bean} here on purpose. A wiring class is model to the executable architecture, so a bean method naming
 * {@link FulfilmentOrderIntakeClient} would make the slice's model depend on an adapter in the same package
 * ({@code checkoutModelDependencies}); the adapter is therefore a {@code @Component} and this class is the one place the six keys
 * of the block are bound — every one of them required, so a pod that loses one fails while the context starts instead of calling
 * fulfilment with an absent credential or an unbounded request.
 *
 * <p>The block is one block and not two, because both hops are one credential: {@code token-uri}, {@code client-id} and
 * {@code client-secret} are the realm's {@code shopping-service-client}, and {@code base-url}, {@code connect-timeout} and
 * {@code read-timeout} bound the one order call (element 12 §Timeout, §Obtaining the scope, D45, Q13).
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(FulfilmentIntakeConfiguration.FulfilmentProperties.class)
class FulfilmentIntakeConfiguration {

    /**
     * The {@code checkout.fulfilment.*} block of {@code application.yml} as it binds. The secret is a deployment's value and
     * never this repository's: it is read here, presented to the token endpoint, and appears in no log line, no event and no
     * refusal detail.
     *
     * <p><strong>All six keys are required, and a missing one stops the pod</strong> — the record is validated where it binds, so a
     * deployment that loses {@code client-secret} fails at startup instead of posting a null credential and answering
     * {@code FULFILMENT_UNAVAILABLE} on every confirm, which would report a configuration defect as an outage nobody can repair.
     * The base URL is normalised once here, because {@code …/orders} built from a value with a trailing slash asks a second path,
     * is answered {@code 404}, and would be read as a definite refusal that releases a frozen order over a typo.
     *
     * @param baseUrl        fulfilment's base URL, the prefix of its one route, its trailing slash removed here
     * @param tokenUri       the realm's client-credentials endpoint for {@code SCOPE_shopping-service}
     * @param clientId       the service's own client, {@code shopping-service-client} in the shipped realm
     * @param clientSecret   that client's secret, supplied by the deployment
     * @param connectTimeout how long the connection may take, {@code 2s} in the shipped block
     * @param readTimeout    how long the answer may take, {@code 10s} in the shipped block
     */
    @ConfigurationProperties("checkout.fulfilment")
    record FulfilmentProperties(String baseUrl, String tokenUri, String clientId, String clientSecret,
            Duration connectTimeout, Duration readTimeout) {

        FulfilmentProperties {
            baseUrl = stated(baseUrl, "base-url").replaceAll("/+$", "");
            tokenUri = stated(tokenUri, "token-uri");
            clientId = stated(clientId, "client-id");
            clientSecret = stated(clientSecret, "client-secret");
            Objects.requireNonNull(connectTimeout, "checkout.fulfilment states no connect-timeout");
            Objects.requireNonNull(readTimeout, "checkout.fulfilment states no read-timeout");
        }

        private static String stated(String value, String key) {
            if (value == null || value.isBlank()) {
                throw new IllegalArgumentException("checkout.fulfilment states no " + key);
            }
            return value.strip();
        }
    }
}
