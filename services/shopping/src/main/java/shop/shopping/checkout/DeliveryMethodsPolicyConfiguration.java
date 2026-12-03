package shop.shopping.checkout;

import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Element 09's wiring, in the shape {@link PaymentConfirmationConfiguration} and {@link OfferSnapshotReadConfiguration} already
 * have: the deployment's block binds into a {@code @ConfigurationProperties} record and the policy is built from it here, so no
 * model type of this slice carries a framework annotation (D3, D4).
 *
 * <p>What it decides is only whether a method is excluded and nothing else: the rules are {@link FixtureDeliveryMethodsPolicy}'s,
 * the catalogue is element 04's and the destination is the choice's. The reserved key is
 * <strong>{@code checkout.delivery.policy.fixture}</strong> — one optional entry per offered code, whose only admitted value is
 * {@code excluded:CONTENT_NOT_ELIGIBLE} (§The fixture). The key is absent from the shipped {@code application.yml}, and absent
 * means the empty map: a deployment that excludes nothing, which is the configuration element 04 §Q10 recommends.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(DeliveryMethodsPolicyConfiguration.DeliveryPolicyProperties.class)
class DeliveryMethodsPolicyConfiguration {

    /**
     * The one adapter behind element 09's port.
     *
     * @param properties the {@code checkout.delivery.policy.*} block
     * @return the decision element 11 §1 renders and element 10 C2 consults
     */
    @Bean
    DeliveryMethodsPolicy deliveryMethodsPolicy(DeliveryPolicyProperties properties) {
        return new FixtureDeliveryMethodsPolicy(properties.fixture());
    }

    /**
     * The {@code checkout.delivery.policy.*} block of {@code application.yml} as it binds: the configured exclusions and nothing
     * else, because a rule is code and only M2 is configured (D4).
     *
     * @param fixture one optional entry per offered method code, {@code []} when the deployment states none
     */
    @ConfigurationProperties("checkout.delivery.policy")
    record DeliveryPolicyProperties(Map<String, String> fixture) {

        DeliveryPolicyProperties {
            fixture = fixture == null ? Map.of() : Map.copyOf(fixture);
        }
    }
}
