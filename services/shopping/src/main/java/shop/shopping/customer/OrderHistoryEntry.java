package shop.shopping.customer;

import java.time.Instant;

/**
 * Element 13 §{@code CustomerProfile} — {@code orderHistory[]}: one order the CRM remembers, in the CRM's own vocabulary, as the
 * customer's view of it.
 *
 * <p>{@link State} is the CRM's three labels and <strong>not</strong> fulfilment's seven wire names: {@code ordered} is the
 * checkout's state and the board's event (D25, element 03 RULE-13) while fulfilment owns the real state machine, so the mapping
 * between the two belongs to a CRM client and never to this record. Display only — no checkout decision reads it.
 *
 * <p>No money travels here: {@link #orderHash()} is the identity a repeat is recognised by and {@code placedAt} orders the
 * history, which leaves nothing for a second price authority to disagree about (element 13 §{@code CustomerProfile}). The plan's
 * OUT list names the profile alone; this record is element 13's own {@code orderHistory[]} row and lives beside it because no
 * other file may own a type of this slice.
 *
 * @param placedAt  the instant the order was placed
 * @param orderHash the order's identity, the value fulfilment keys intake on (element 12)
 * @param state     one of the CRM's three labels
 */
public record OrderHistoryEntry(Instant placedAt, String orderHash, State state) {

    /** The CRM's own three labels — not fulfilment's seven states (element 13 §{@code CustomerProfile}). */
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
