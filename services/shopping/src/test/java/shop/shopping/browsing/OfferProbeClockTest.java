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

/**
 * Element 12 RULE-4's probe: {@code confirm_at} names the instant the page quotes with only while
 * {@code browsing.estimate.confirm-at-probe} is {@code true}, and is ignored — the clock answers — everywhere else.
 *
 * <p>The clock is fixed at {@code 2026-11-26T10:00Z}, which is {@code 11:00} in the configuration's {@code Europe/Warsaw}: before
 * the lane's {@code 18:00} cut-off, so the clock's own answer is dispatch that Thursday and arrival the Friday —
 * {@code 2026-11-27}, which is not the golden's date. With the probe honoured the same request answers {@code 2026-12-03}, the day
 * {@code prototypes/offer-api.prove.md} step 1 states, and the assertion holds because the parameter decides and not the wall.
 *
 * <p><strong>The whole chain is proved, without a context.</strong> {@code quotesTheGoldensDate…} holds the decision,
 * {@code answersTheClocksDayOnTheRoute…} holds the use case to it — the slice's service as {@code browsing-http-api} wires it, over
 * the real adapters — and {@code shipsTheProbeOff…} holds the shipped {@code application.yml} to the {@code false} the route is
 * proved with, because an inverted or renamed key would otherwise pass every other gate. The one thing left to
 * {@code OfferControllerTest} is the serialized body with the flag on, which is the same view type either way.
 */
class OfferProbeClockTest {

    /** The shipped block itself, read from the module's main resources — never a test-resource file of the same name. */
    private static final Resource SHIPPED = new FileSystemResource("src/main/resources/application.yml");

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-26T10:00:00Z"), ZoneOffset.UTC);

    private static final String CONFIRM_AT = "2026-12-02T17:40";

    private static final String OFFER = "17215270927";

    /** The day the clock answers: dispatch {@code 2026-11-26} (before the {@code 18:00} cut-off), one working day on. */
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

    /** The route hands the parameter to the probe and not to the calculation: with the flag off the answer is the clock's day. */
    @Test
    void answersTheClocksDayOnTheRouteWhenTheDeploymentDoesNotHonourTheProbe() {
        OfferView page = page(new EstimateProbe(CLOCK, false)).offer(OFFER, CONFIRM_AT);

        assertThat(page.eta().etaDate()).isEqualTo(CLOCKS_DAY);
        assertThat(page.eta().lineShown()).isTrue();
    }

    /** The shipped key is {@code false}, and the key a deployment states is the one the record reads. */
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
