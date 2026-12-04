package shop.shopping.delivery;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;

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

    public static List<Lane> theSameLaneTwice() {
        return List.of(new Lane("DPD", "standard", DOMESTIC, 1, Lane.Source.configuration),
                new Lane("DPD", "standard", DOMESTIC, 2, Lane.Source.configuration));
    }

    public static List<Lane> aNearAndAFarLaneOfOneService() {
        return List.of(new Lane("DPD", "standard", DOMESTIC, 1, Lane.Source.configuration),
                new Lane("DPD", "standard", REMOTE, 2, Lane.Source.configuration));
    }

    public static Lane aLaneWithoutItsSource() {
        return new Lane("DPD", "standard", DOMESTIC, 1, null);
    }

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
