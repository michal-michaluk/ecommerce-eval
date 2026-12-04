package shop.shopping.handover;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

import shop.shopping.money.Totals;

public record HandoverAnswer(
        String handoverId,
        String basketId,
        Instant createdAt,
        String customerId,
        String currency,
        List<String> selection,
        long revision,
        Totals totals) {

    public HandoverAnswer {
        Objects.requireNonNull(handoverId, "handoverId");
        Objects.requireNonNull(basketId, "basketId");
        Objects.requireNonNull(createdAt, "createdAt");
        Objects.requireNonNull(customerId, "customerId");
        Objects.requireNonNull(currency, "currency");
        Objects.requireNonNull(totals, "totals");
        selection = List.copyOf(selection);
    }

    public static HandoverAnswer of(Handover handover) {
        return new HandoverAnswer(handover.handoverId(), handover.basketId(), handover.createdAt(),
                handover.customerId(), handover.currency(),
                handover.selection().stream().map(Handover.Line::offerId).sorted().toList(),
                handover.revision(), handover.totals());
    }
}
