package shop.shopping.delivery;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Objects;

/**
 * The working-day projection the estimate actually walks: the zone its dates are read in, the days of the week a warehouse is
 * closed, and the dates it is closed — element 08 §Shape {@code calendar}, RULE-3, element 07 RULE-3.
 *
 * <p><strong>It is derived from one configuration and never maintained beside it</strong> (RULE-3): {@link #of} is the only
 * derivation this package offers, and it copies the three members its configuration holds, so a holiday added to a configuration is
 * a holiday the next estimate walks and there is no second list to forget. The configuration is the authority; this is the view of
 * it a calculation reads without holding a version, a lane or a cap.
 *
 * <p>No clock lives here and the zone is never defaulted: {@link #timeZone()} is the configuration's own, {@link #isWorkingDay} is
 * asked about a date the caller already holds (element 07 §Role — {@code now} arrives in the request), and no host default zone is
 * read anywhere, so a deployment in another zone answers the same dates.
 *
 * @param timeZone    the zone the configuration's dates and times are read in
 * @param weekendDays the days of the week the warehouse is closed
 * @param holidays    the dates the warehouse is closed, as calendar dates in {@code timeZone}
 */
public record WorkingCalendar(ZoneId timeZone, List<DayOfWeek> weekendDays, List<LocalDate> holidays) {

    public WorkingCalendar {
        Objects.requireNonNull(timeZone, "timeZone");
        weekendDays = List.copyOf(Objects.requireNonNull(weekendDays, "weekendDays"));
        holidays = List.copyOf(Objects.requireNonNull(holidays, "holidays"));
    }

    /**
     * The calendar a configuration states — the projection element 08 RULE-3 defines, built from the configuration and never from a
     * second source.
     *
     * @param configuration the configuration whose weekend and holidays this calendar walks
     * @return that configuration's working-day projection
     */
    public static WorkingCalendar of(DeliveryTimeConfiguration configuration) {
        Objects.requireNonNull(configuration, "configuration");
        return new WorkingCalendar(configuration.timeZone(), configuration.weekendDays(), configuration.holidays());
    }

    /**
     * Whether a date is a working day: neither one of the configured weekend days nor one of the configured holidays (element 07
     * RULE-3). Both exclusions are read from this projection, so a Saturday and the 24th of December are closed for the same
     * reason and neither is a special case of the calculation.
     *
     * @param date the calendar date to ask about, already read in {@link #timeZone()}
     * @return true when the warehouse works that day
     */
    public boolean isWorkingDay(LocalDate date) {
        Objects.requireNonNull(date, "date");
        return !weekendDays.contains(date.getDayOfWeek()) && !holidays.contains(date);
    }
}
