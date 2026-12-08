package shop.shopping.basket;

import java.util.Optional;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import shop.shopping.delivery.DeliveryTimeConfigurationRead;
import shop.shopping.delivery.DeliveryTimeConfigurationFixture;

@TestConfiguration
public class BasketEstimateConfiguration {

    @Bean
    @Primary
    DeliveryTimeConfigurationRead theSeededConfiguration() {
        return country -> Optional.of(DeliveryTimeConfigurationFixture.theSeededConfiguration())
                .filter(configuration -> configuration.country().equals(country));
    }
}
