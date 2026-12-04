package shop.shopping.checkout;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(CustomerDataConfiguration.CrmProperties.class)
class CustomerDataConfiguration {

    @Bean
    CustomerData customerData(CrmProperties properties) {
        return new FixtureCustomerData(properties.fault());
    }

    @ConfigurationProperties("checkout.crm")
    record CrmProperties(String fault) {
    }
}
