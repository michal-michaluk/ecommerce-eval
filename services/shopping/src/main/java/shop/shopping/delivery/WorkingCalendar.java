package shop.shopping.delivery;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Objects;

public record WorkingCalendar(ZoneId timeZone, List<DayOfWeek> weekendDays, List<LocalDate> holidays) {

    public WorkingCalendar {
        Objects.requireNonNull(timeZone, "timeZone");
        weekendDays = List.copyOf(Objects.requireNonNull(weekendDays, "weekendDays"));
        holidays = List.copyOf(Objects.requireNonNull(holidays, "holidays"));
    }

    public static WorkingCalendar of(DeliveryTimeConfiguration configuration) {
        Objects.requireNonNull(configuration, "configuration");
        return new WorkingCalendar(configuration.timeZone(), configuration.weekendDays(), configuration.holidays());
    }

    public boolean isWorkingDay(LocalDate date) {
        Objects.requireNonNull(date, "date");
        return !weekendDays.contains(date.getDayOfWeek()) && !holidays.contains(date);
    }
}
