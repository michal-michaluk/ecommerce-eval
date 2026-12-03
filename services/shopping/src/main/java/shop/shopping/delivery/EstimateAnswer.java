package shop.shopping.delivery;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * What element 07 answers for one shipment: a calendar date <em>and the stages that produced it</em>, or a named reason why no date
 * exists — and never both (D18, D20, RULE-6).
 *
 * <p><strong>The answer carries its computation</strong> (D18): {@code dispatchDay} is the day the warehouse hands the parcel over,
 * {@code transitDays} the working days the lane states, {@code calendar} which working-day projection was walked, and
 * {@code etaDate} where the walk arrived. A reader can therefore see which stage produced the day — a front end may render the date
 * alone, an operator can tell a late cut-off from a long lane without recomputing anything.
 *
 * <p><strong>A date never exists beside a reason, and a refusal carries no stage at all.</strong> {@code etaDate},
 * {@code dispatchDay}, {@code transitDays} and {@code calendar} are present exactly when {@code reason} is absent: a dispatch day
 * printed next to {@code NO_LEG_DATA} would be half an answer, and a reader would take it for a date that is only missing its last
 * step. The pairing is checked once, here, so no caller repeats it.
 *
 * <p>{@code blockedItems} names the lines that stopped the estimate, each with its own reason (D21), and is empty whenever nothing
 * is blocked — including a dated answer. {@code capApplied} states what the horizon cap did to this date: {@code none}, always,
 * because the shipped configuration caps nothing and no date is ever truncated by a configured cap (D19, RULE-9) — the configuration
 * carries the cap it may state, and this answer states that it applied none of it.
 *
 * <p>{@code version} is the configuration version the answer was computed under (RULE-5/`MIXED_VERSIONS`): one answer reads one
 * version, and a caller that joins two answers can see whether the numbers behind them agreed instead of averaging two documents.
 *
 * <p><strong>There is no aggregation.</strong> No maximum, no minimum, no basket field: two shipments are two answers (D22), and a
 * caller that wants the latest day reads {@code etaDate} of each — the answer offers nothing to compare, which is what makes it
 * impossible to publish one shipment's date as another's.
 *
 * @param etaDate      the calendar date the customer is quoted, absent when {@code reason} is present
 * @param dispatchDay  the day the warehouse hands over, absent when {@code reason} is present
 * @param transitDays  the lane's working days, absent when {@code reason} is present
 * @param calendar     the working-day projection walked, as {@code <country>-<year>w<week>}, absent when {@code reason} is present
 * @param reason       why there is no date, absent exactly when there is one
 * @param blockedItems the lines that blocked the date, empty when none did
 * @param capApplied   what the configured cap did to this date — {@code none} on every answer (D19)
 * @param version      the configuration version this answer was computed under (RULE-5)
 */
public record EstimateAnswer(
        LocalDate etaDate,
        LocalDate dispatchDay,
        Integer transitDays,
        String calendar,
        EstimateReason reason,
        List<BlockedItem> blockedItems,
        DeliveryTimeConfiguration.Cap capApplied,
        int version) {

    public EstimateAnswer {
        Objects.requireNonNull(blockedItems, "blockedItems");
        Objects.requireNonNull(capApplied, "capApplied");
        blockedItems = List.copyOf(blockedItems);
        if (reason == null) {
            ensureTheStagesAreThere(etaDate, dispatchDay, transitDays, calendar);
        } else {
            ensureNoStageIsStated(etaDate, dispatchDay, transitDays, calendar);
        }
    }

    /**
     * The answer a computed date is published as: the stage it was dispatched on, the lane's days, the projection walked and the
     * day the walk arrived at.
     *
     * <p>Nothing is blocked and no cap applied — the two facts a dated answer always states, so the calculation never has to repeat
     * them and cannot state them differently in two places.
     *
     * @param dispatchDay the day the warehouse hands the parcel over
     * @param transitDays the lane's working days, at least one (element 08 RULE-1)
     * @param calendar    the projection walked, as {@code <country>-<year>w<week>}
     * @param etaDate     the day counting from the day after dispatch arrives at
     * @param version     the configuration version this answer is computed under
     * @return the dated answer
     */
    public static EstimateAnswer dated(
            LocalDate dispatchDay, int transitDays, String calendar, LocalDate etaDate, int version) {
        return new EstimateAnswer(etaDate, dispatchDay, transitDays, calendar, null, List.of(),
                DeliveryTimeConfiguration.Cap.none(), version);
    }

    /**
     * The answer an absence is published as: one of the five reasons, and the lines that carried it when it was a line's reason.
     *
     * @param reason       why there is no date, never a sixth reason
     * @param blockedItems the lines that blocked the date, empty for a reason of the shipment's own
     * @param version      the configuration version this answer is computed under
     * @return the refusal, carrying no stage of a computation
     */
    public static EstimateAnswer refused(EstimateReason reason, List<BlockedItem> blockedItems, int version) {
        return new EstimateAnswer(null, null, null, null, Objects.requireNonNull(reason, "reason"), blockedItems,
                DeliveryTimeConfiguration.Cap.none(), version);
    }

    private static void ensureTheStagesAreThere(
            LocalDate etaDate, LocalDate dispatchDay, Integer transitDays, String calendar) {
        Objects.requireNonNull(etaDate, "etaDate");
        Objects.requireNonNull(dispatchDay, "dispatchDay");
        Objects.requireNonNull(transitDays, "transitDays");
        Objects.requireNonNull(calendar, "calendar");
    }

    private static void ensureNoStageIsStated(
            LocalDate etaDate, LocalDate dispatchDay, Integer transitDays, String calendar) {
        if (etaDate != null || dispatchDay != null || transitDays != null || calendar != null) {
            throw new IllegalArgumentException("a refusal carries no stage of a computation, got dispatch " + dispatchDay
                    + ", " + transitDays + " days, calendar " + calendar + ", eta " + etaDate);
        }
    }
}
