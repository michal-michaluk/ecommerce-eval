package shop.fulfillment.parcel;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.web.client.RestClient;

import shop.fulfillment.kernel.CarrierPort;

@Configuration(proxyBeanMethods = false)
class CarrierIntegration {

    static final int DEFAULT_WEIGHT_GRAMS = 1000;

    private static final String SENDER = CarrierHttpClient.Settings.PREFIX + ".sender.";
    private static final String WEIGHT_GRAMS = CarrierHttpClient.Settings.PREFIX + ".weight-grams";

    @Bean
    @ConditionalOnProperty(prefix = CarrierHttpClient.Settings.PREFIX, name = "token")
    CarrierPort carrierPort(ObjectProvider<RestClient.Builder> http, Environment configuration) {
        return new CarrierHttpClient(http.getIfAvailable(RestClient::builder).build(),
                CarrierHttpClient.Settings.from(configuration));
    }

    @Bean
    CarrierRegistration carrierRegistration(Environment configuration) {
        return CarrierRegistration.builder()
                .senderStreet(configuration.getProperty(SENDER + "street", ""))
                .senderCity(configuration.getProperty(SENDER + "city", ""))
                .senderPostalCode(configuration.getProperty(SENDER + "postal-code", ""))
                .senderCountry(configuration.getProperty(SENDER + "country", ""))
                .weightGrams(configuration.getProperty(WEIGHT_GRAMS, Integer.class, DEFAULT_WEIGHT_GRAMS))
                .build();
    }
}
