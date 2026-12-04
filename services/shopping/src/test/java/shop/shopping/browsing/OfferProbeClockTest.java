package shop.shopping.browsing;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import shop.shopping.delivery.DeliveryRates;
import shop.shopping.delivery.DeliveryTimeConfiguration;
import shop.shopping.offer.OfferContent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class OfferProbeClockTest {

    private static final Resource SHIPPED = new FileSystemResource("src/main/resources/application.yml");

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-26T10:00:00Z"), ZoneOffset.UTC);

    private static final String CONFIRM_AT = "2026-12-02T17:40";

    private static final String OFFER = "17215270927";

    private static final LocalDate CLOCKS_DAY = LocalDate.parse("2026-11-27");

    @Test
    void ignoresTheProbeAndQuotesTheClocksOwnDayWhenTheFlagIsOff() {
        EtaView eta = etaOf(new EstimateProbe(CLOCK, false));

        assertThat(eta.etaDate()).isEqualTo(CLOCKS_DAY);
    }

    @Test
    void quotesTheGoldensDateWhenTheFlagIsOn() {
        EtaView eta = etaOf(new EstimateProbe(CLOCK, true));

        assertThat(eta.etaDate()).isEqualTo(LocalDate.parse("2026-12-03"));
        assertThat(eta.cutoff()).isEqualTo("kup do 18:00");
        assertThat(eta.cost().amount()).isEqualTo("0,00");
        assertThat(eta.freeWhen()).isEqualTo("SMART");
    }

    @Test
    void answersTheClocksDayOnTheRouteWhenTheDeploymentDoesNotHonourTheProbe() {
        OfferView page = page(new EstimateProbe(CLOCK, false)).offer(OFFER, CONFIRM_AT);

        assertThat(page.eta().etaDate()).isEqualTo(CLOCKS_DAY);
        assertThat(page.eta().lineShown()).isTrue();
    }

    @Test
    void shipsTheProbeOffAndReadsTheKeyADeploymentStates() {
        MockEnvironment shipped = environmentOf(SHIPPED);
        assertThat(bound(shipped).confirmAtProbe()).isFalse();

        shipped.setProperty("browsing.estimate.confirm-at-probe", "true");
        assertThat(bound(shipped).confirmAtProbe()).isTrue();
    }

    private static EtaView etaOf(EstimateProbe probe) {
        return OfferView.of(offer(), configuration(), probe, CONFIRM_AT, DeliveryRates.defaultRates()).eta();
    }

    private static BrowsingService page(EstimateProbe probe) {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer provider = MockRestServiceServer.bindTo(builder).build();
        provider.expect(requestTo(ProviderFixture.BASE_URL + "/offers/" + OFFER))
                .andRespond(withSuccess(ProviderHttpFixture.OFFER, APPLICATION_JSON));
        provider.expect(requestTo(ProviderFixture.BASE_URL + "/delivery-time-configuration?country=PL"))
                .andRespond(withSuccess(ProviderHttpFixture.CONFIGURATION, APPLICATION_JSON));
        return ProviderFixture.offerPage(builder.build(), ProviderFault.none, probe);
    }

    private static OfferContent offer() {
        return ProviderFixture.offerRead(clientOf("/offers/" + OFFER, ProviderHttpFixture.OFFER), ProviderFault.none)
                .read(OFFER).orElseThrow();
    }

    private static DeliveryTimeConfiguration configuration() {
        return ProviderFixture
                .configurationRead(clientOf("/delivery-time-configuration?country=PL", ProviderHttpFixture.CONFIGURATION),
                        ProviderFault.none)
                .read("PL").orElseThrow();
    }

    private static RestClient clientOf(String route, String body) {
        RestClient.Builder builder = RestClient.builder();
        provider(builder, route, body);
        return builder.build();
    }

    private static void provider(RestClient.Builder builder, String route, String body) {
        MockRestServiceServer.bindTo(builder).build()
                .expect(requestTo(ProviderFixture.BASE_URL + route))
                .andRespond(withSuccess(body, APPLICATION_JSON));
    }

    private static BrowsingConfiguration.EstimateProperties bound(MockEnvironment environment) {
        return Binder.get(environment)
                .bind("browsing.estimate", Bindable.of(BrowsingConfiguration.EstimateProperties.class))
                .get();
    }

    private static MockEnvironment environmentOf(Resource resource) {
        MockEnvironment environment = new MockEnvironment();
        sourcesOf(resource).forEach(source -> environment.getPropertySources().addLast(source));
        return environment;
    }

    private static List<PropertySource<?>> sourcesOf(Resource resource) {
        try {
            return new YamlPropertySourceLoader().load("configured", resource);
        } catch (IOException unreadable) {
            throw new UncheckedIOException(unreadable);
        }
    }
}
