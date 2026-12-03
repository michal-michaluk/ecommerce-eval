package shop.shopping.delivery;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static shop.shopping.delivery.DeliveryTimeConfigurationFixture.aConfigurationOfVersion;
import static shop.shopping.delivery.DeliveryTimeConfigurationFixture.aConfigurationThatNamesNoDefaultLane;
import static shop.shopping.delivery.DeliveryTimeConfigurationFixture.aConfigurationWithTransit;
import static shop.shopping.delivery.DeliveryTimeConfigurationFixture.aLaneOfNoTransitDay;
import static shop.shopping.delivery.DeliveryTimeConfigurationFixture.aLaneWithoutItsSource;
import static shop.shopping.delivery.DeliveryTimeConfigurationFixture.aNearAndAFarLaneOfOneService;
import static shop.shopping.delivery.DeliveryTimeConfigurationFixture.theSameLaneTwice;
import static shop.shopping.delivery.DeliveryTimeConfigurationFixture.theSeededConfiguration;

/**
 * Element 08: the configuration the estimate reads, pinned against the wire of element 09 step 4, and the three faults of
 * element 07's {@code a broken configuration is refused, not silently repaired} — each refused by its own name.
 */
class DeliveryTimeConfigurationTest {

    @Test
    void readsTheSeededConfigurationWhole() {
        DeliveryTimeConfiguration configuration = theSeededConfiguration();

        assertThat(configuration.version()).isEqualTo(1);
        assertThat(configuration.country()).isEqualTo("PL");
        assertThat(configuration.timeZone()).isEqualTo(ZoneId.of("Europe/Warsaw"));
        assertThat(configuration.granularity()).isEqualTo(DeliveryTimeConfiguration.Granularity.calendar_date);
        assertThat(configuration.quantile()).isEqualTo(50);
        assertThat(configuration.cap()).isEqualTo(DeliveryTimeConfiguration.Cap.none());
        assertThat(configuration.weekendDays()).containsExactly(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY);
        assertThat(configuration.holidays()).containsExactly(
                LocalDate.of(2026, 11, 11), LocalDate.of(2026, 12, 24), LocalDate.of(2026, 12, 25), LocalDate.of(2026, 12, 26));
        assertThat(configuration.defaultLane()).isEqualTo(new DeliveryTimeConfiguration.DefaultLane("DPD", "smart"));
        assertThat(configuration.defaultDeliveryZone()).isEqualTo("PL-domestic");
    }

    @Test
    void readsTheThreeCutoffsAsTimesOfDay() {
        List<Cutoff> cutoffs = theSeededConfiguration().cutoffs();

        assertThat(cutoffs).hasSize(3);
        assertThat(cutoffs.getFirst().warehouse()).isEqualTo("WAW-1");
        assertThat(cutoffs.getFirst().time()).isEqualTo(LocalTime.of(17, 50));
        assertThat(cutoffs.get(1).time()).isEqualTo(LocalTime.of(18, 0));
        assertThat(cutoffs.get(2).warehouse()).isEqualTo("KRK-1");
        assertThat(cutoffs.get(2).time()).isEqualTo(LocalTime.of(15, 0));
    }

    @Test
    void readsTheFourLanesOfConfiguration() {
        List<Lane> transit = theSeededConfiguration().transit();

        assertThat(transit).hasSize(4);
        assertThat(transit.get(1).carrier()).isEqualTo("DPD");
        assertThat(transit.get(1).service()).isEqualTo("smart");
        assertThat(transit.get(1).days()).isEqualTo(1);
        assertThat(transit.get(2).deliveryZone()).isEqualTo("PL-domestic");
        assertThat(transit.get(2).days()).isEqualTo(2);
        assertThat(transit.getLast().deliveryZone()).isEqualTo("PL-remote");
        assertThat(transit).allSatisfy(lane -> assertThat(lane.source()).isEqualTo(Lane.Source.configuration));
    }

    @Test
    void refusesTheSameLaneTwice() {
        assertThatThrownBy(() -> aConfigurationWithTransit(theSameLaneTwice()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageStartingWith("DUPLICATE_LANE")
                .hasMessageContaining("DPD × standard × PL-domestic");
    }

    @Test
    void keepsTwoLanesOfOneCarrierAndServiceApartByTheirZone() {
        DeliveryTimeConfiguration configuration = aConfigurationWithTransit(aNearAndAFarLaneOfOneService());

        assertThat(configuration.transit()).hasSize(2);
        assertThat(configuration.transit().getLast().days()).isEqualTo(2);
    }

    @Test
    void refusesATransitRowWithoutItsSource() {
        assertThatThrownBy(DeliveryTimeConfigurationFixture::aLaneWithoutItsSource)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageStartingWith("ROW_WITHOUT_SOURCE")
                .hasMessageContaining("DPD × standard × PL-domestic");
    }

    @Test
    void refusesASecondVersionMixedIntoOneAnswer() {
        assertThatThrownBy(() -> DeliveryTimeConfiguration.agreedVersion(
                List.of(theSeededConfiguration(), aConfigurationOfVersion(2))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageStartingWith("MIXED_VERSIONS");
    }

    @Test
    void agreesOnTheOneVersionOfSeveralDocuments() {
        assertThat(DeliveryTimeConfiguration.agreedVersion(
                List.of(theSeededConfiguration(), aConfigurationOfVersion(1))))
                .isEqualTo(1);
    }

    @Test
    void refusesAVersionOfNoDocument() {
        assertThatThrownBy(() -> DeliveryTimeConfiguration.agreedVersion(List.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("no configuration document is read");
    }

    @Test
    void carriesTheDefaultLaneAPageQuotesWith() {
        assertThat(theSeededConfiguration().defaultLane().carrier()).isEqualTo("DPD");
        assertThat(theSeededConfiguration().defaultLane().service()).isEqualTo("smart");
    }

    @Test
    void refusesAConfigurationWithoutItsDefaultLane() {
        assertThatThrownBy(DeliveryTimeConfigurationFixture::aConfigurationThatNamesNoDefaultLane)
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("defaultLane");
    }

    @Test
    void refusesALaneThatEncodesSameDayDelivery() {
        assertThatThrownBy(DeliveryTimeConfigurationFixture::aLaneOfNoTransitDay)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("states 0 transit days");
    }
}
