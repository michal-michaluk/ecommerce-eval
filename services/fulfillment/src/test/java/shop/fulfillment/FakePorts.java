package shop.fulfillment;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

import shop.fulfillment.kernel.CarrierPort;
import shop.fulfillment.kernel.WarehouseStock;
import shop.fulfillment.parcel.FakeCarrierPort;
import shop.fulfillment.processing.FakeWarehouseStock;

@TestConfiguration
public class FakePorts {

    @Bean
    WarehouseStock warehouseStock() {
        return new FakeWarehouseStock();
    }

    @Bean
    CarrierPort carrierPort() {
        return new FakeCarrierPort();
    }
}
