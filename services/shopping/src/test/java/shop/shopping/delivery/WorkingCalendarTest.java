package shop.shopping.delivery;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static shop.shopping.delivery.DeliveryTimeConfigurationFixture.aConfigurationIn;
import static shop.shopping.delivery.DeliveryTimeConfigurationFixture.aConfigurationWithHolidays;
import static shop.shopping.delivery.DeliveryTimeConfigurationFixture.theSeededConfiguration;

/**
 * Element 08 RULE-3 and element 07 RULE-3: the calendar is the projection of one configuration, a Saturday and the 24th of
 * December are both closed by it, and a day that is neither is worked.
 */
class WorkingCalendarTest {

    @Test
    void closesTheConfiguredWeekend() {
        WorkingCalendar calendar = WorkingCalendar.of(theSeededConfiguration());

        assertThat(calendar.isWorkingDay(LocalDate.of(2026, 12, 5))).isFalse();
        assertThat(calendar.isWorkingDay(LocalDate.of(2026, 12, 6))).isFalse();
    }

    @Test
    void closesAConfiguredHoliday() {
        WorkingCalendar calendar = WorkingCalendar.of(theSeededConfiguration());

        assertThat(calendar.isWorkingDay(LocalDate.of(2026, 12, 24))).isFalse();
        assertThat(calendar.isWorkingDay(LocalDate.of(2026, 11, 11))).isFalse();
    }

    @Test
    void worksOnADayThatIsNeither() {
        WorkingCalendar calendar = WorkingCalendar.of(theSeededConfiguration());

        assertThat(calendar.isWorkingDay(LocalDate.of(2026, 12, 2))).isTrue();
        assertThat(calendar.isWorkingDay(LocalDate.of(2026, 12, 7))).isTrue();
    }

    @Test
    void isTheProjectionOfItsConfiguration() {
        DeliveryTimeConfiguration configuration = theSeededConfiguration();

        assertThat(WorkingCalendar.of(configuration).timeZone()).isEqualTo(configuration.timeZone());
        assertThat(WorkingCalendar.of(configuration).weekendDays()).isEqualTo(configuration.weekendDays());
        assertThat(WorkingCalendar.of(configuration).holidays()).isEqualTo(configuration.holidays());
    }

    @Test
    void changesWithTheConfigurationItProjectsAndIsNeverMaintainedBesideIt() {
        WorkingCalendar withoutTheEleventh = WorkingCalendar.of(aConfigurationWithHolidays(List.of(LocalDate.of(2026, 12, 24))));

        assertThat(withoutTheEleventh.isWorkingDay(LocalDate.of(2026, 11, 11))).isTrue();
        assertThat(WorkingCalendar.of(theSeededConfiguration()).isWorkingDay(LocalDate.of(2026, 11, 11))).isFalse();
    }

    @Test
    void readsTheZoneOfItsConfigurationRatherThanTheHostDefault() {
        WorkingCalendar calendar = WorkingCalendar.of(aConfigurationIn(ZoneId.of("Asia/Tokyo")));

        assertThat(calendar.timeZone()).isEqualTo(ZoneId.of("Asia/Tokyo"));
    }
}
