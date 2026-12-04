package shop.shopping.browsing;

import java.time.Duration;

import org.springframework.web.client.RestClient;

import shop.shopping.delivery.DeliveryRates;
import shop.shopping.delivery.DeliveryTimeConfigurationRead;
import shop.shopping.offer.OfferContentRead;

/**
 * The three adapters over one configured block, so a test states the fault it observes instead of repeating the wiring, and the two
 * values the shipped block states for the local stand-in (element 09 §Runtime and owner).
 */
public final class ProviderFixture {

    /** The provider's address in a test: no socket is opened, the answer comes from the caller's own HTTP client. */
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

    /**
     * The offer page's use case over one HTTP client — the slice as {@code browsing-http-api} wires it, so a test drives the service
     * and the probe together without a Spring context.
     *
     * @param http  the client both provider reads answer through
     * @param fault how the provider answers
     * @param probe the confirmation instant the page quotes with
     * @return the slice's service, its three reads and the estimate's rate table
     */
    static BrowsingService offerPage(RestClient http, ProviderFault fault, EstimateProbe probe) {
        BrowsingConfiguration.ProviderProperties settings = settings(fault);
        return new BrowsingService(new ProviderOfferClient(ProviderHttpClient.over(http, settings), settings),
                new ProviderResultSetClient(ProviderHttpClient.over(http, settings)),
                new ProviderConfigurationClient(ProviderHttpClient.over(http, settings)), probe,
                DeliveryRates.defaultRates());
    }
}
