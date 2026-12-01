package shop.shopping.checkout;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Element 07's wiring, in the shape {@link CheckoutConfiguration} already has: the deployment's block binds into a
 * {@code @ConfigurationProperties} record and the port is built from it here, so no model type of this slice carries a framework
 * annotation (D3, D15).
 *
 * <p>What it decides is only which adapter answers and with what. The fixture is the increment's one implementation (D15), the
 * method code arrives from {@code checkout.payment.method-code} instead of being hardcoded (Q-07-2, RULE-8) and the fault
 * arrives from {@code checkout.payment.fault}, never from a runtime fault endpoint (D46). Neither key has a default in code: an
 * absent one is a configuration defect refused while the bean is created.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(PaymentConfirmationConfiguration.PaymentProperties.class)
class PaymentConfirmationConfiguration {

    /**
     * The one adapter behind element 07's port.
     *
     * @param properties the {@code checkout.payment.*} block
     * @return the confirmation every confirm of this slice asks for
     */
    @Bean
    PaymentConfirmations paymentConfirmations(PaymentProperties properties) {
        return new FixturePaymentConfirmations(properties.methodCode(), properties.fault());
    }

    /**
     * The {@code checkout.payment.*} block of {@code application.yml} as it binds: the method the fixture answers with and the
     * fault it is told to produce. Both stay raw configuration values — reading them is the one place a defect is refused.
     *
     * @param methodCode the opaque method code the confirmation names, {@code PAY_DEFERRED} in the shipped block (Q-07-2)
     * @param fault      {@code none}, {@code unavailable}, {@code declined} or {@code amount-mismatch} (D46)
     */
    @ConfigurationProperties("checkout.payment")
    record PaymentProperties(String methodCode, String fault) {
    }
}
