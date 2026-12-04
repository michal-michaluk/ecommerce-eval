package shop.fulfillment.processing;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.web.client.RestClient;

import java.time.Clock;

import shop.fulfillment.kernel.WarehouseStock;

@Configuration(proxyBeanMethods = false)
class InvenTreeWarehouseIntegration {

    @Bean
    @ConditionalOnProperty(prefix = InvenTreeWarehouseClient.Settings.PREFIX, name = "token")
    WarehouseStock warehouseStock(ObjectProvider<RestClient.Builder> http, Environment configuration, Clock clock,
                                 WarehouseReservationRepository reservations) {
        return new InvenTreeWarehouseClient(http.getIfAvailable(RestClient::builder).build(),
                InvenTreeWarehouseClient.Settings.from(configuration), reservations, clock);
    }
}
