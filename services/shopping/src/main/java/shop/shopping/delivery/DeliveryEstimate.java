package shop.shopping.delivery;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.WeekFields;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Element 07: the delivery estimate as a <strong>pure calculation</strong> — one shipment in, one {@link EstimateAnswer} out, and
 * nothing else in between.
 *
 * <p><strong>No clock, no I/O, no aggregation.</strong> {@code now} arrives in the {@link Shipment} (element 07 §Role), the numbers
 * arrive in the {@link DeliveryTimeConfiguration} this object is built from, and no repository, no port and no
 * {@code ZoneId.systemDefault()} is read: a deployment in another time zone answers the same dates, because the only zone in play is
 * the configuration's own. One shipment is answered per call (D22) — no maximum, no minimum, no basket field — so two shipments of
 * one basket are two answers and neither can become the other's date.
 *
 * <p><strong>The walk.</strong> The confirmation instant arrives as a wall-clock time <em>already</em> read in the configuration's
 * zone (element 07 §Inputs) — nothing is converted here and no zone is defaulted, so a caller that composed it from another zone
 * changed the answer before it arrived and this calculation cannot see it. Its date is the dispatch candidate: that day when it is a
 * working day <em>and</em> the instant is before the warehouse's cut-off for this lane, otherwise the next working day (RULE-1).
 * Counting starts the day <em>after</em> dispatch — dispatch is day zero (RULE-2) — and walks {@code transitDays} working days, a
 * working day being neither a configured weekend day nor a configured holiday (RULE-3), the projection {@link WorkingCalendar#of}
 * derives from this configuration and never a second maintained list.
 *
 * <p><strong>No date is a named answer.</strong> The checks run in one stated order, and the first that applies names the absence
 * (RULE-6, D20): the first blocked line in the shipment's own item order (its own state names the reason), then the made-to-order
 * flag, then a warehouse with no cut-off for {@code warehouse × carrier × service} ({@code NO_CUTOFF_CONFIGURED}), then a lane with no
 * transit row for {@code carrier × service × delivery_zone} ({@code NO_LEG_DATA}).
 * The cut-off is asked before the lane because a shipment whose warehouse cannot dispatch at all is not a shipment whose lane is
 * unconfigured, and the prove document's {@code express} case is both: it answers {@code NO_CUTOFF_CONFIGURED}. A reason never
 * shares an answer with a date, and a blocked line carries its own reason beside the other lines' own status (RULE-7, D21).
 *
 * <p><strong>The switches are carried, never applied.</strong> {@code quantile} is the percentile the configuration states its days
 * at — {@code p50} — and it changes no number here (D17); {@code cap} is a horizon an operator may have stated and no date is
 * truncated by it (D19, RULE-9), so every answer states {@code capApplied: none}. Both are read only where they are stated, in the
 * configuration.
 *
 * <p><strong>The calendar the walk started in</strong> is named in the answer as {@code <country>-<year>w<week>} (D18), the week
 * and its year both taken from the dispatch day under one stated numbering: week 1 begins on the year's first Monday-based week of
 * seven whole days, and the days before it belong to the previous year's last week. That is the numbering the prove document's labels
 * are consistent with — dispatch {@code 2026-12-02} … {@code 2026-12-04} name {@code PL-2026w48}, {@code 2026-12-07} names
 * {@code PL-2026w49}, {@code 2026-12-28} names {@code PL-2026w52} — and it is <em>not</em> ISO-8601, which would answer one week
 * higher for every one of them. A document-level ratification of that convention is open (element 07 §Open): until it lands this is the
 * only numbering that reproduces the goldens, and it never leaves a week 0 or a day attributed to the wrong year. The projection itself
 * is the configuration's (RULE-3) and is pinned by {@link EstimateAnswer#version()}, so the label names the span and the version names
 * the calendar.
 *
 * @param configuration the configuration every number of this calculation comes from, never a default and never a second source
 */
public record DeliveryEstimate(DeliveryTimeConfiguration configuration) {

    private static final WeekFields WEEKS_OF_THE_YEAR = WeekFields.of(DayOfWeek.MONDAY, 7);

    public DeliveryEstimate {
        Objects.requireNonNull(configuration, "configuration");
    }

    /**
     * The estimate of one shipment — a dated answer, or one of the five reasons and never a throw (RULE-6, D15).
     *
     * @param shipment the shipment, its confirmation instant read in this configuration's time zone
     * @return the date with its computation, or the named reason why there is none
     */
    public EstimateAnswer calculate(Shipment shipment) {
        Objects.requireNonNull(shipment, "shipment");
        List<BlockedItem> blocked = blockedItemsOf(shipment);
        Optional<Cutoff> cutoff = cutoffOf(shipment);
        Optional<Lane> lane = laneOf(shipment);
        return absenceOf(shipment, blocked, cutoff, lane)
                .map(reason -> EstimateAnswer.refused(reason, blocked, configuration.version()))
                .orElseGet(() -> dated(shipment, cutoff.get(), lane.get()));
    }

    /** The reason the shipment has no date, or empty when both configuration rows are there for the caller to read. */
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
