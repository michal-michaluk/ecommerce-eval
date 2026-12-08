package shop.shopping.checkout;

import java.time.Duration;
import java.util.Objects;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(FulfilmentIntakeConfiguration.FulfilmentProperties.class)
class FulfilmentIntakeConfiguration {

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
