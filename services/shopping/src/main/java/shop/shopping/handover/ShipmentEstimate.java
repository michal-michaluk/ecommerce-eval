package shop.shopping.handover;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

import shop.shopping.delivery.BlockedItem;
import shop.shopping.delivery.EstimateAnswer;
import shop.shopping.delivery.EstimateReason;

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

    public static ShipmentEstimate of(String seller, EstimateAnswer answer) {
        Objects.requireNonNull(answer, "answer");
        return new ShipmentEstimate(seller, answer.etaDate(), answer.dispatchDay(), answer.transitDays(),
                answer.calendar(), answer.reason(), answer.blockedItems());
    }
}
