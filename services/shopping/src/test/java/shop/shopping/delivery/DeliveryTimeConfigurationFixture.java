package shop.shopping.delivery;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;

/**
 * element 09 step 4's {@code delivery-time-configuration} golden — the configuration every estimate in this slice reads — and the
 * faults element 07's {@code a broken configuration is refused, not silently repaired} states, one factory per case.
 *
 * <p>It is the one place a wide constructor is called, so a test states a case in business terms instead of a twelve-argument
 * {@code new} ({@code test.new-needs-factory}). Provenance: {@link #theSeededConfiguration()} and the four factories it is built
 * from carry the golden's literals verbatim — {@code version: 1}, {@code Europe/Warsaw}, {@code p50} as the percentile 50,
 * {@code cap: none}, the four holidays, the three cut-offs ({@code "17:50"}, {@code "18:00"}, {@code "15:00"}) and the four lane
 * rows. The remaining factories carry the cases element 07 needs: two rows of one triple, one carrier and service in two zones, and
 * the three shapes a configuration is refused for — no source on a row, no default lane, a lane of zero transit days.
 */
public class DeliveryTimeConfigurationFixture {

    public static final int VERSION = 1;
    public static final String POLAND = "PL";
    public static final String WARSAW = "Europe/Warsaw";
    public static final String DOMESTIC = "PL-domestic";
    public static final String REMOTE = "PL-remote";

    private DeliveryTimeConfigurationFixture() {
    }

    public static DeliveryTimeConfiguration theSeededConfiguration() {
        return new DeliveryTimeConfiguration(VERSION, POLAND, ZoneId.of(WARSAW),
                DeliveryTimeConfiguration.Granularity.calendar_date, 50, DeliveryTimeConfiguration.Cap.none(),
                theSeededWeekendDays(), theSeededHolidays(),
                new DeliveryTimeConfiguration.DefaultLane("DPD", "smart"), DOMESTIC,
                theSeededCutoffs(), theSeededTransit());
    }

    public static DeliveryTimeConfiguration aConfigurationOfVersion(int version) {
        return aConfiguration(version, theSeededDefaultLane(), theSeededTransit());
    }

    public static DeliveryTimeConfiguration aConfigurationWithTransit(List<Lane> transit) {
        return aConfiguration(VERSION, theSeededDefaultLane(), transit);
    }

    public static DeliveryTimeConfiguration aConfigurationWithHolidays(List<LocalDate> holidays) {
        return new DeliveryTimeConfiguration(VERSION, POLAND, ZoneId.of(WARSAW),
                DeliveryTimeConfiguration.Granularity.calendar_date, 50, DeliveryTimeConfiguration.Cap.none(),
                theSeededWeekendDays(), holidays, theSeededDefaultLane(), DOMESTIC,
                theSeededCutoffs(), theSeededTransit());
    }

    public static DeliveryTimeConfiguration aConfigurationIn(ZoneId timeZone) {
        return new DeliveryTimeConfiguration(VERSION, POLAND, timeZone,
                DeliveryTimeConfiguration.Granularity.calendar_date, 50, DeliveryTimeConfiguration.Cap.none(),
                theSeededWeekendDays(), theSeededHolidays(), theSeededDefaultLane(), DOMESTIC,
                theSeededCutoffs(), theSeededTransit());
    }

    /** A configuration that states no {@code default_lane} — a shape the record refuses, kept here so the refusal is a case. */
    public static DeliveryTimeConfiguration aConfigurationThatNamesNoDefaultLane() {
        return new DeliveryTimeConfiguration(VERSION, POLAND, ZoneId.of(WARSAW),
                DeliveryTimeConfiguration.Granularity.calendar_date, 50, DeliveryTimeConfiguration.Cap.none(),
                theSeededWeekendDays(), theSeededHolidays(), null, DOMESTIC, theSeededCutoffs(), theSeededTransit());
    }

    public static List<DayOfWeek> theSeededWeekendDays() {
        return List.of(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY);
    }

    public static List<LocalDate> theSeededHolidays() {
        return List.of(LocalDate.of(2026, 11, 11), LocalDate.of(2026, 12, 24),
                LocalDate.of(2026, 12, 25), LocalDate.of(2026, 12, 26));
    }

    public static List<Cutoff> theSeededCutoffs() {
        return List.of(new Cutoff("WAW-1", "DPD", "standard", LocalTime.of(17, 50)),
                new Cutoff("WAW-1", "DPD", "smart", LocalTime.of(18, 0)),
                new Cutoff("KRK-1", "INPOST", "locker", LocalTime.of(15, 0)));
    }

    public static List<Lane> theSeededTransit() {
        return List.of(new Lane("DPD", "standard", DOMESTIC, 1, Lane.Source.configuration),
                new Lane("DPD", "smart", DOMESTIC, 1, Lane.Source.configuration),
                new Lane("INPOST", "locker", DOMESTIC, 2, Lane.Source.configuration),
                new Lane("DPD", "standard", REMOTE, 2, Lane.Source.configuration));
    }

    public static DeliveryTimeConfiguration.DefaultLane theSeededDefaultLane() {
        return new DeliveryTimeConfiguration.DefaultLane("DPD", "smart");
    }

    /** One triple configured twice — {@code DUPLICATE_LANE}, whatever the two rows disagree on (RULE-1). */
    public static List<Lane> theSameLaneTwice() {
        return List.of(new Lane("DPD", "standard", DOMESTIC, 1, Lane.Source.configuration),
                new Lane("DPD", "standard", DOMESTIC, 2, Lane.Source.configuration));
    }

    /** One carrier and service whose two zones are two lanes, not one lane twice — element 07's {@code PL-remote} case. */
    public static List<Lane> aNearAndAFarLaneOfOneService() {
        return List.of(new Lane("DPD", "standard", DOMESTIC, 1, Lane.Source.configuration),
                new Lane("DPD", "standard", REMOTE, 2, Lane.Source.configuration));
    }

    /** A row that states no {@code source} — {@code ROW_WITHOUT_SOURCE} (RULE-4). */
    public static Lane aLaneWithoutItsSource() {
        return new Lane("DPD", "standard", DOMESTIC, 1, null);
    }

    /** A row of no transit days — the same-day delivery element 07 RULE-2 forbids the configuration to encode. */
    public static Lane aLaneOfNoTransitDay() {
        return new Lane("DPD", "smart", DOMESTIC, 0, Lane.Source.configuration);
    }

    private static DeliveryTimeConfiguration aConfiguration(
            int version, DeliveryTimeConfiguration.DefaultLane defaultLane, List<Lane> transit) {
        return new DeliveryTimeConfiguration(version, POLAND, ZoneId.of(WARSAW),
                DeliveryTimeConfiguration.Granularity.calendar_date, 50, DeliveryTimeConfiguration.Cap.none(),
                theSeededWeekendDays(), theSeededHolidays(), defaultLane, DOMESTIC, theSeededCutoffs(), transit);
    }
}
