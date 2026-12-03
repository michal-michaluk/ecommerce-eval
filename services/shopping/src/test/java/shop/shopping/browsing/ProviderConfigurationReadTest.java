package shop.shopping.browsing;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.response.DefaultResponseCreator;
import org.springframework.web.client.RestClient;

import shop.shopping.delivery.Cutoff;
import shop.shopping.delivery.DeliveryTimeConfiguration;
import shop.shopping.delivery.DeliveryTimeConfigurationRead;
import shop.shopping.delivery.Lane;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

/**
 * Element 09's second route as element 08's document: the golden that answers a configuration, the refusal that answers none, and the
 * two faults a document of this shape carries — a lane configured twice and a row that claims to be a measurement.
 *
 * <p>Every value is asserted as the configuration states it, never recomputed here: this adapter carries a calendar, it does not walk
 * one (element 07, RULE-5).
 */
class ProviderConfigurationReadTest {

    private static final String ROUTE = "/delivery-time-configuration?country=";

    /** Element 09 step 4: the whole configuration, as configuration and never as a measurement. */
    private static final String CONFIGURATION = """
            {
              "version": 1,
              "country": "PL",
              "time_zone": "Europe/Warsaw",
              "granularity": "calendar_date",
              "quantile": "p50",
              "cap": "none",
              "weekend_days": ["SAT", "SUN"],
              "holidays": ["2026-11-11", "2026-12-24", "2026-12-25", "2026-12-26"],
              "default_lane": { "carrier": "DPD", "service": "smart" },
              "default_delivery_zone": "PL-domestic",
              "cutoffs": [
                { "warehouse": "WAW-1", "carrier": "DPD", "service": "standard", "time": "17:50" },
                { "warehouse": "WAW-1", "carrier": "DPD", "service": "smart", "time": "18:00" },
                { "warehouse": "KRK-1", "carrier": "INPOST", "service": "locker", "time": "15:00" }
              ],
              "transit": [
                { "carrier": "DPD", "service": "standard", "delivery_zone": "PL-domestic", "days": 1, "source": "configuration" },
                { "carrier": "DPD", "service": "smart", "delivery_zone": "PL-domestic", "days": 1, "source": "configuration" },
                { "carrier": "INPOST", "service": "locker", "delivery_zone": "PL-domestic", "days": 2, "source": "configuration" },
                { "carrier": "DPD", "service": "standard", "delivery_zone": "PL-remote", "days": 2, "source": "configuration" }
              ]
            }""";

    /** Element 09 step 5: a country nobody configured, refused rather than answered empty. */
    private static final String NO_CONFIGURATION = """
            { "code": "NO_CONFIGURATION", "country": "XX" }""";

    private static final String ONE_LANE = """
            { "carrier": "DPD", "service": "standard", "delivery_zone": "PL-domestic", "days": 1, "source": "%s" }""";

    private final RestClient.Builder builder = RestClient.builder();

    private final MockRestServiceServer provider = MockRestServiceServer.bindTo(builder).build();

    @Test
    void mapsTheConfigurationTheProviderAnswers() {
        expect("PL", answered(200, CONFIGURATION));

        assertThat(read(ProviderFault.none).read("PL")).contains(ProviderConfigurationFixture.theConfiguration());
        provider.verify();
    }

    @Test
    void answersNoConfigurationForACountryTheProviderDoesNotConfigure() {
        expect("XX", answered(404, NO_CONFIGURATION));

        assertThat(read(ProviderFault.none).read("XX")).isEmpty();
        provider.verify();
    }

    @Test
    void refusesADocumentThatConfiguresOneLaneTwice() {
        expect("PL", answered(200, CONFIGURATION.replace(ProviderConfigurationFixture.aLane("configuration"),
                ProviderConfigurationFixture.aLane("configuration") + ", "
                        + ProviderConfigurationFixture.aLane("configuration"))));

        assertThatThrownBy(() -> read(ProviderFault.none).read("PL"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("DUPLICATE_LANE");
    }

    @Test
    void refusesATransitRowThatClaimsNoConfiguredSource() {
        expect("PL", answered(200, CONFIGURATION.replace(ProviderConfigurationFixture.aLane("configuration"),
                ProviderConfigurationFixture.aLane("measured"))));

        assertThatThrownBy(() -> read(ProviderFault.none).read("PL"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("ROW_WITHOUT_SOURCE");
    }

    @Test
    void failsLoudlyOnAPropertyNoReadOfThisSliceModels() {
        expect("PL", answered(200, CONFIGURATION.replaceFirst("\\{",
                """
                        { "retired_at": "2026-01-01",""")));

        assertThatThrownBy(() -> read(ProviderFault.none).read("PL"))
                .isInstanceOf(ProviderUnreadable.class)
                .hasMessageContaining("retired_at");
    }

    @Test
    void answersAReadFailedWhenTheDocumentStatesNoQuantile() {
        expect("PL", answered(200, CONFIGURATION.replace("\"quantile\": \"p50\",", "")));

        assertThatThrownBy(() -> read(ProviderFault.none).read("PL"))
                .isInstanceOf(ProviderUnreadable.class)
                .hasMessageContaining("quantile");
    }

    @Test
    void answersAReadFailedWhenTheDocumentStatesACapNoGoldenStates() {
        expect("PL", answered(200, CONFIGURATION.replace("\"cap\": \"none\"", "\"cap\": \"5\"")));

        assertThatThrownBy(() -> read(ProviderFault.none).read("PL"))
                .isInstanceOf(ProviderUnreadable.class)
                .hasMessageContaining("cap");
    }

    @Test
    void answersAReadFailedWhenTheFaultRefusesTheCall() {
        assertThatThrownBy(() -> read(ProviderFault.unreadable).read("PL"))
                .isInstanceOf(ProviderUnreadable.class)
                .hasMessageContaining("refuses the call");
        provider.verify();
    }

    @Test
    void refusesAReadThatNamesNoCountry() {
        assertThatThrownBy(() -> read(ProviderFault.none).read(null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("no country");
    }

    private void expect(String country, DefaultResponseCreator answer) {
        provider.expect(requestTo(ProviderFixture.BASE_URL + ROUTE + country)).andRespond(answer);
    }

    private DeliveryTimeConfigurationRead read(ProviderFault fault) {
        return ProviderFixture.configurationRead(builder.build(), fault);
    }

    private static DefaultResponseCreator answered(int status, String body) {
        return withStatus(HttpStatusCode.valueOf(status)).contentType(MediaType.APPLICATION_JSON).body(body);
    }

    /** Element 08's document as element 09's fourth golden states it. */
    public static final class ProviderConfigurationFixture {

        private ProviderConfigurationFixture() {
        }

        static DeliveryTimeConfiguration theConfiguration() {
            return new DeliveryTimeConfiguration(1, "PL", ZoneId.of("Europe/Warsaw"),
                    DeliveryTimeConfiguration.Granularity.calendar_date, 50, DeliveryTimeConfiguration.Cap.none(),
                    List.of(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY),
                    List.of(LocalDate.parse("2026-11-11"), LocalDate.parse("2026-12-24"),
                            LocalDate.parse("2026-12-25"), LocalDate.parse("2026-12-26")),
                    new DeliveryTimeConfiguration.DefaultLane("DPD", "smart"), "PL-domestic",
                    List.of(new Cutoff("WAW-1", "DPD", "standard", LocalTime.parse("17:50")),
                            new Cutoff("WAW-1", "DPD", "smart", LocalTime.parse("18:00")),
                            new Cutoff("KRK-1", "INPOST", "locker", LocalTime.parse("15:00"))),
                    List.of(new Lane("DPD", "standard", "PL-domestic", 1, Lane.Source.configuration),
                            new Lane("DPD", "smart", "PL-domestic", 1, Lane.Source.configuration),
                            new Lane("INPOST", "locker", "PL-domestic", 2, Lane.Source.configuration),
                            new Lane("DPD", "standard", "PL-remote", 2, Lane.Source.configuration)));
        }

        static String aLane(String source) {
            return ONE_LANE.formatted(source);
        }
    }
}
