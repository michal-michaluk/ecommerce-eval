package shop.shopping.browsing;

import java.time.Duration;

import org.springframework.web.client.RestClient;

import shop.shopping.delivery.DeliveryRates;
import shop.shopping.delivery.DeliveryTimeConfigurationRead;
import shop.shopping.offer.OfferContentRead;

public final class ProviderFixture {

    static final String BASE_URL = "http://provider.test";

    private ProviderFixture() {
    }

    static BrowsingConfiguration.ProviderProperties settings(ProviderFault fault) {
        return settings(BASE_URL, fault);
    }

    static BrowsingConfiguration.ProviderProperties settings(String baseUrl, ProviderFault fault) {
        return new BrowsingConfiguration.ProviderProperties(baseUrl, fault, Duration.ofSeconds(2),
                Duration.ofSeconds(5));
    }

    static OfferContentRead offerRead(RestClient http, ProviderFault fault) {
        BrowsingConfiguration.ProviderProperties settings = settings(fault);
        return new ProviderOfferClient(ProviderHttpClient.over(http, settings), settings);
    }

    static DeliveryTimeConfigurationRead configurationRead(RestClient http, ProviderFault fault) {
        return new ProviderConfigurationClient(ProviderHttpClient.over(http, settings(fault)));
    }

    static ProviderResultSetClient resultSetRead(RestClient http, ProviderFault fault) {
        return new ProviderResultSetClient(ProviderHttpClient.over(http, settings(fault)));
    }

    static BrowsingService offerPage(RestClient http, ProviderFault fault, EstimateProbe probe) {
        BrowsingConfiguration.ProviderProperties settings = settings(fault);
        return new BrowsingService(new ProviderOfferClient(ProviderHttpClient.over(http, settings), settings),
                new ProviderResultSetClient(ProviderHttpClient.over(http, settings)),
                new ProviderConfigurationClient(ProviderHttpClient.over(http, settings)), probe,
                DeliveryRates.defaultRates());
    }
}
