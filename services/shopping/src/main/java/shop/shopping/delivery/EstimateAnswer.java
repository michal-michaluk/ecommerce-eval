package shop.shopping.delivery;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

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

    public static EstimateAnswer dated(
            LocalDate dispatchDay, int transitDays, String calendar, LocalDate etaDate, int version) {
        return new EstimateAnswer(etaDate, dispatchDay, transitDays, calendar, null, List.of(),
                DeliveryTimeConfiguration.Cap.none(), version);
    }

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
