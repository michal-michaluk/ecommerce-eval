package shop.shopping.handover;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

import shop.shopping.delivery.BlockedItem;
import shop.shopping.delivery.EstimateAnswer;
import shop.shopping.delivery.EstimateReason;

/**
 * One seller shipment's delivery answer, carried with the seller it belongs to — the date element 07 computed for that shipment
 * together with the stages that produced it, or the named reason there is none (D18, D22).
 *
 * <p><strong>One shipment, one answer.</strong> Nothing here aggregates: no latest day, no window, no basket-level field. Two
 * shipments are two of these, and a caller that wants the latest day reads {@link #etaDate()} of each — the record offers nothing to
 * compare, which is what makes it impossible to publish one shipment's date as another's (element 07 RULE-8, element 13 RULE-3).
 *
 * <p><strong>It is the calculation's answer, flattened.</strong> The seven facts {@code EstimateAnswer} states are carried as they are
 * — the date and its three stages, the reason, the blocked lines — and the two it states for a reader that joins documents, the
 * applied cap and the configuration version, are not: no caller of a handover joins two configurations, and this record is stored as
 * JSON beside the checkout, where a sealed component is neither read nor written. {@link #of} is the one translation from the
 * calculation's answer into that shape, so no caller flattens it a second way.
 *
 * <p>It lives in {@code handover/} for the reason {@link shop.shopping.delivery.Estimate} did: it is part of the payload the basket
 * composes and the checkout slice may read, so it must live in a shared model package and no slice type may cross
 * ({@code structure.concept-package-value-objects-only}). The basket renders it and the handover carries it — one shape for both, so a
 * date the screen shows cannot disagree with a date the checkout receives.
 *
 * @param seller       the seller whose shipment this answer is for — the identity the basket groups its rows by (RULE-7)
 * @param etaDate      the day the customer is quoted, absent exactly when there is no date
 * @param dispatchDay  the day the warehouse hands over, absent when there is no date
 * @param transitDays  the lane's working days, absent when there is no date
 * @param calendar     the working-day projection walked ({@code PL-2026w48}), absent when there is no date
 * @param reason       why there is no date, absent exactly when there is one
 * @param blockedItems the lines that stopped the date, each with its own reason, empty when none did
 */
public record ShipmentEstimate(
        String seller,
        LocalDate etaDate,
        LocalDate dispatchDay,
        Integer transitDays,
        String calendar,
        EstimateReason reason,
        List<BlockedItem> blockedItems) {

    public ShipmentEstimate {
        Objects.requireNonNull(seller, "seller");
        if (reason == null && (etaDate == null || dispatchDay == null || transitDays == null || calendar == null)) {
            throw new IllegalArgumentException(
                    "a dated answer carries its three stages, got dispatch " + dispatchDay + ", " + transitDays
                            + " days, calendar " + calendar + ", eta " + etaDate);
        }
        if (reason != null && (etaDate != null || dispatchDay != null || transitDays != null || calendar != null)) {
            throw new IllegalArgumentException("a refusal carries no stage of a computation, got dispatch " + dispatchDay
                    + ", " + transitDays + " days, calendar " + calendar + ", eta " + etaDate);
        }
        blockedItems = List.copyOf(Objects.requireNonNull(blockedItems, "blockedItems"));
    }

    /**
     * The answer one shipment's calculation produced, as the view and the handover carry it.
     *
     * @param seller  the seller the answer belongs to
     * @param answer  element 07's answer for that shipment
     * @return the same answer, flattened
     */
    public static ShipmentEstimate of(String seller, EstimateAnswer answer) {
        Objects.requireNonNull(answer, "answer");
        return new ShipmentEstimate(seller, answer.etaDate(), answer.dispatchDay(), answer.transitDays(),
                answer.calendar(), answer.reason(), answer.blockedItems());
    }
}
