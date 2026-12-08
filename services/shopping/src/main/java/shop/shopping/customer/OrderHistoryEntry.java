package shop.shopping.customer;

import java.time.Instant;

public record OrderHistoryEntry(Instant placedAt, String orderHash, State state) {

    public enum State {
        reported,
        processing,
        delivered
    }

    public OrderHistoryEntry {
        if (placedAt == null) {
            throw new IllegalArgumentException("a history entry states no placedAt");
        }
        if (orderHash == null || orderHash.isBlank()) {
            throw new IllegalArgumentException("a history entry states no orderHash");
        }
        if (state == null) {
            throw new IllegalArgumentException("the history entry of " + orderHash + " states no state");
        }
    }
}
