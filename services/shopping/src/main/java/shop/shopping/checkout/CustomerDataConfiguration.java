package shop.shopping.checkout;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Element 13's wiring, in the shape {@link PaymentConfirmationConfiguration} and {@link OfferSnapshotReadConfiguration} already
 * have: the deployment's {@code checkout.crm.*} block binds into a {@code @ConfigurationProperties} record and the port is built
 * from it here, so no model type of this slice carries a framework annotation (D3, D46).
 *
 * <p>What it decides is only how the fixture answers. The fault arrives from configuration, never from a runtime fault endpoint,
 * and has no default in code: an absent one is a configuration defect refused while the bean is created, so a pod whose block is
 * lost cannot silently answer as though the CRM were healthy (D46, D11). The plan's OUT list omits this wiring class, because D46
 * puts the fault in a configuration property and this bean is what a deployment's {@code checkout.crm.fault} reaches.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(CustomerDataConfiguration.CrmProperties.class)
class CustomerDataConfiguration {

    /**
     * The one adapter behind element 13's port.
     *
     * @param properties the {@code checkout.crm.*} block
     * @return the CRM every caller reaches through the port
     */
    @Bean
    CustomerData customerData(CrmProperties properties) {
        return new FixtureCustomerData(properties.fault());
    }

    /**
     * The {@code checkout.crm.*} block of {@code application.yml} as it binds — the fault and nothing else, because the seeds are
     * the fixture's own until a CRM client replaces it.
     *
     * @param fault {@code none} or {@code unavailable} (D46)
     */
    @ConfigurationProperties("checkout.crm")
    record CrmProperties(String fault) {
    }
}
