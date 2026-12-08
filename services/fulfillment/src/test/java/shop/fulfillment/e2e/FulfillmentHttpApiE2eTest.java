package shop.fulfillment.e2e;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import shop.fulfillment.kernel.CarrierPort;
import shop.fulfillment.kernel.WarehouseStock;
import shop.fulfillment.parcel.FakeCarrierPort;
import shop.fulfillment.processing.FakeWarehouseStock;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT,
        properties = "server.port=" + FulfillmentE2eVariables.APP_PORT)
@ActiveProfiles("integration-test")
class FulfillmentHttpApiE2eTest {

    @DynamicPropertySource
    static void world(DynamicPropertyRegistry registry) {
        FulfillmentRealmFixture.installRealm();
        registry.add("spring.security.oauth2.resourceserver.jwt.issuer-uri", FulfillmentRealmFixture::issuer);
    }

    @TestConfiguration
    static class Warehouse {

        @Bean
        WarehouseStock warehouseStock() {
            return new FakeWarehouseStock();
        }
    }

    @TestConfiguration
    static class Carrier {

        @Bean
        CarrierPort carrierPort() {
            return new FakeCarrierPort();
        }
    }

    @Test
    void runsEveryRequestOfTheContractOfElement11() {
        assertThat(HurlSuiteFixture.run(FulfillmentE2eVariables.current()))
                .as("hurl --test e2e/fulfillment-api.hurl — the report above names the first request that is not green")
                .isZero();
    }
}
