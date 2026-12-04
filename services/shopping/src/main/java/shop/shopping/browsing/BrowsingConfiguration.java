package shop.shopping.browsing;

import java.time.Clock;
import java.time.Duration;
import java.util.Objects;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import shop.shopping.delivery.DeliveryRates;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({BrowsingConfiguration.ProviderProperties.class,
        BrowsingConfiguration.EstimateProperties.class, BrowsingConfiguration.RateProperties.class})
class BrowsingConfiguration {

    @Bean
    EstimateProbe estimateProbe(Clock clock, EstimateProperties settings) {
        return new EstimateProbe(clock, settings.confirmAtProbe());
    }

    @Bean
    DeliveryRates deliveryRates(RateProperties settings) {
        DeliveryRates stated = DeliveryRates.defaultRates();
        return new DeliveryRates(
                settings.rate() == null ? stated.ratePerShipment() : settings.rate(),
                settings.freeWhenSmart() == null ? stated.freeWhenSmart() : settings.freeWhenSmart());
    }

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

    @ConfigurationProperties("browsing.estimate")
    record EstimateProperties(boolean confirmAtProbe) {
    }

    @ConfigurationProperties("basket.delivery")
    record RateProperties(Long rate, Boolean freeWhenSmart) {
    }
}
