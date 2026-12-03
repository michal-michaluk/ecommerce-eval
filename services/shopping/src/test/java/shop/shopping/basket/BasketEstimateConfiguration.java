package shop.shopping.basket;

import java.util.Optional;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import shop.shopping.delivery.DeliveryTimeConfigurationRead;
import shop.shopping.delivery.DeliveryTimeConfigurationFixture;

/**
 * The provider's {@code delivery-time-configuration} as the basket's tests hold it: the seeded document of element 09, bound to the
 * port the estimate reads, so a rendered basket dates its shipments without a provider socket and without a container.
 *
 * <p>It is imported by the tests that answer basket content — never by the browsing slice's own, which go over the real adapter and
 * the real HTTP answer (element 09 §Contract) — and it is {@code @Primary}, so the deployment's adapter is still there, unchanged and
 * unread. A basket and an offer page therefore still walk one document: it is the seeded one, stated by a test.
 */
@TestConfiguration
public class BasketEstimateConfiguration {

    @Bean
    @Primary
    DeliveryTimeConfigurationRead theSeededConfiguration() {
        return country -> Optional.of(DeliveryTimeConfigurationFixture.theSeededConfiguration())
                .filter(configuration -> configuration.country().equals(country));
    }
}
