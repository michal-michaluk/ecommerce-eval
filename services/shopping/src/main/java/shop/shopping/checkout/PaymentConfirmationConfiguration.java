package shop.shopping.checkout;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(PaymentConfirmationConfiguration.PaymentProperties.class)
class PaymentConfirmationConfiguration {

    @Bean
    PaymentConfirmations paymentConfirmations(PaymentProperties properties) {
        return new FixturePaymentConfirmations(properties.methodCode(), properties.fault());
    }

    @ConfigurationProperties("checkout.payment")
    record PaymentProperties(String methodCode, String fault) {
    }
}
