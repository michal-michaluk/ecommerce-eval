package shop.shopping.checkout;

import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(DeliveryMethodsPolicyConfiguration.DeliveryPolicyProperties.class)
class DeliveryMethodsPolicyConfiguration {

    @Bean
    DeliveryMethodsPolicy deliveryMethodsPolicy(DeliveryPolicyProperties properties) {
        return new FixtureDeliveryMethodsPolicy(properties.fixture());
    }

    @ConfigurationProperties("checkout.delivery.policy")
    record DeliveryPolicyProperties(Map<String, String> fixture) {

        DeliveryPolicyProperties {
            fixture = fixture == null ? Map.of() : Map.copyOf(fixture);
        }
    }
}
