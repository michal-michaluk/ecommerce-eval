package shop.shopping.delivery;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.WeekFields;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public record DeliveryEstimate(DeliveryTimeConfiguration configuration) {

    private static final WeekFields WEEKS_OF_THE_YEAR = WeekFields.of(DayOfWeek.MONDAY, 7);

    public DeliveryEstimate {
        Objects.requireNonNull(configuration, "configuration");
    }

    public EstimateAnswer calculate(Shipment shipment) {
        Objects.requireNonNull(shipment, "shipment");
        List<BlockedItem> blocked = blockedItemsOf(shipment);
        Optional<Cutoff> cutoff = cutoffOf(shipment);
        Optional<Lane> lane = laneOf(shipment);
        return absenceOf(shipment, blocked, cutoff, lane)
                .map(reason -> EstimateAnswer.refused(reason, blocked, configuration.version()))
                .orElseGet(() -> dated(shipment, cutoff.get(), lane.get()));
    }

    private static Optional<EstimateReason> absenceOf(
            Shipment shipment, List<BlockedItem> blocked, Optional<Cutoff> cutoff, Optional<Lane> lane) {
        if (!blocked.isEmpty()) {
            return Optional.of(blocked.getFirst().reason());
        }
        if (shipment.customOrder()) {
            return Optional.of(EstimateReason.CUSTOM_ORDER);
        }
        if (cutoff.isEmpty()) {
            return Optional.of(EstimateReason.NO_CUTOFF_CONFIGURED);
        }
        return lane.isEmpty() ? Optional.of(EstimateReason.NO_LEG_DATA) : Optional.empty();
    }

    private EstimateAnswer dated(Shipment shipment, Cutoff cutoff, Lane lane) {
        WorkingCalendar calendar = WorkingCalendar.of(configuration);
        LocalDate dispatchDay = dispatchDayOf(shipment, cutoff, calendar);
        return EstimateAnswer.dated(dispatchDay, lane.days(), calendarOf(dispatchDay),
                addWorkingDays(dispatchDay, lane.days(), calendar), configuration.version());
    }

    private static LocalDate dispatchDayOf(Shipment shipment, Cutoff cutoff, WorkingCalendar calendar) {
        LocalDate confirmedOn = shipment.confirmAt().toLocalDate();
        boolean beforeTheCutoff = shipment.confirmAt().toLocalTime().isBefore(cutoff.time());
        return calendar.isWorkingDay(confirmedOn) && beforeTheCutoff ? confirmedOn : nextWorkingDay(confirmedOn, calendar);
    }

    private static LocalDate nextWorkingDay(LocalDate day, WorkingCalendar calendar) {
        LocalDate next = day.plusDays(1);
        while (!calendar.isWorkingDay(next)) {
            next = next.plusDays(1);
        }
        return next;
    }

    private static LocalDate addWorkingDays(LocalDate dispatchDay, int transitDays, WorkingCalendar calendar) {
        LocalDate arrived = dispatchDay;
        for (int counted = 0; counted < transitDays; counted++) {
            arrived = nextWorkingDay(arrived, calendar);
        }
        return arrived;
    }

    private static List<BlockedItem> blockedItemsOf(Shipment shipment) {
        return shipment.items().stream()
                .filter(item -> !item.availability().allowsHandOff())
                .map(BlockedItem::blocking)
                .toList();
    }

    private Optional<Cutoff> cutoffOf(Shipment shipment) {
        return configuration.cutoffs().stream()
                .filter(cutoff -> cutoff.warehouse().equals(shipment.warehouse()))
                .filter(cutoff -> cutoff.carrier().equals(shipment.carrier()))
                .filter(cutoff -> cutoff.service().equals(shipment.service()))
                .findFirst();
    }

    private Optional<Lane> laneOf(Shipment shipment) {
        return configuration.transit().stream()
                .filter(lane -> lane.carrier().equals(shipment.carrier()))
                .filter(lane -> lane.service().equals(shipment.service()))
                .filter(lane -> lane.deliveryZone().equals(shipment.deliveryZone()))
                .findFirst();
    }

    private String calendarOf(LocalDate dispatchDay) {
        return "%s-%dw%02d".formatted(configuration.country(),
                dispatchDay.get(WEEKS_OF_THE_YEAR.weekBasedYear()),
                dispatchDay.get(WEEKS_OF_THE_YEAR.weekOfWeekBasedYear()));
    }
}
