package shop.shopping.checkout;

import lombok.AllArgsConstructor;

import java.time.Instant;
import java.util.Objects;

import shop.shopping.customer.Recipient;
import shop.shopping.delivery.DeliveryChoice;
import shop.shopping.handover.Handover;
import shop.shopping.money.Money;
import shop.shopping.error.ShoppingException;

/**
 * One checkout as the only object allowed to change it (element 03): the process that spans the delivery choice, the recipient,
 * the payment confirmation, the guard and the order, and owns the transitions between them (D20).
 *
 * <p>Its lifecycle is closed — {@code open → confirmed → ordered} plus exactly one back-edge, {@code confirmed → open}, and no
 * fourth state (RULE-13, D25). {@code ordered} is irreversible (RULE-10); the back-edge is performed only by
 * {@link #release()}, which the caller reaches on a <em>definite</em> fulfilment refusal (D38) and which keeps everything the
 * customer entered — recipient and delivery — while clearing what the freeze wrote, so a released checkout never shows a paid
 * amount it no longer holds.
 *
 * <p>Two commands never re-decide. {@link #confirm} on a checkout that already holds a frozen order keeps that order untouched,
 * so the retry of a {@code confirmed} checkout re-sends a byte-identical body and fulfilment answers one order either way
 * (RULE-12); {@link #markOrdered} on {@code ordered} is a no-op for the same reason. The freeze point is the payment
 * confirmation, not the guard, which is why the caller confirms only after it succeeded (RULE-13, element 11 §4).
 *
 * <p>A newer handover re-prices the same checkout in place (D25, RULE-7): the rows, the totals, the estimate and the revision are
 * replaced, the recipient is kept because it never came from the handover (D24), and the delivery is re-validated — cleared when
 * the caller says it no longer holds for the new content. A revision older than the held one is refused with the code the intake
 * already answers (RULE-3); the same revision with another digest is accepted, because the payload changed after the basket
 * failed to store the previous one (RULE-4).
 *
 * <p>Nothing here reads a clock, publishes, or asks anybody anything: the caller passes the instant the guarded action passed, and
 * no guard verdict is ever stored — it is recomputed on every read while {@code open} (D27, DoD28).
 */
@AllArgsConstructor
class CheckoutProcessEditor {

    private final String checkoutId;

    private Handover handover;
    private CheckoutState state;
    private long revision;
    private String contentDigest;
    private DeliveryChoice delivery;
    private Recipient recipient;
    private String orderBody;
    private String orderHash;
    private Instant placedAt;
    private Money paidTotal;
    private String processingId;
    private String fulfilmentState;

    /**
     * Opens the checkout a handover creates — the only way one exists, because it is keyed by the basket and comes from no empty
     * state at all (RULE-1, RULE-2).
     *
     * @param handover   the payload the basket composed, already filtered on its side
     * @param checkoutId the identity minted once for it, stable across revisions (RULE-1, D25)
     * @return an {@code open} checkout holding that handover and nothing decided yet
     */
    static CheckoutProcessEditor open(Handover handover, String checkoutId) {
        Objects.requireNonNull(handover, "handover");
        Objects.requireNonNull(checkoutId, "checkoutId");
        return new CheckoutProcessEditor(checkoutId, handover, CheckoutState.open, handover.revision(),
                handover.contentDigest(), null, null, null, null, null, null, null, null);
    }

    /**
     * The editor rebuilt from its stored snapshot — the same values, ready for the next command.
     *
     * @param snapshot the row as the adapter read it
     * @return the process that row describes
     */
    static CheckoutProcessEditor restore(CheckoutProcess snapshot) {
        Objects.requireNonNull(snapshot, "snapshot");
        return new CheckoutProcessEditor(snapshot.checkoutId(), snapshot.handover(), snapshot.state(),
                snapshot.revision(), snapshot.contentDigest(), snapshot.delivery(), snapshot.recipient(),
                snapshot.orderBody(), snapshot.orderHash(), snapshot.placedAt(), snapshot.paidTotal(),
                snapshot.processingId(), snapshot.fulfilmentState());
    }

    /**
     * Replaces the held handover with a newer revision of the same checkout (D25, RULE-7).
     *
     * <p>The recipient survives, the delivery survives only while it still holds for the new content (D24), and everything else —
     * lines, totals, estimate, revision, digest — is the newer handover's own. A checkout whose order is frozen is not re-priced
     * at all: {@code confirmed} answers {@code CHECKOUT_NOT_OPEN} to every command, and the intake refuses such a handover before
     * this is reached (RULE-13, D29).
     *
     * @param newer          the handover at the newer revision
     * @param deliveryHolds  whether the held delivery choice is still feasible for the new content
     */
    void reprice(Handover newer, boolean deliveryHolds) {
        Objects.requireNonNull(newer, "handover");
        ensureStateIs(CheckoutState.open);
        ensureNotOlderThanTheHeldRevision(newer);
        handover = newer;
        revision = newer.revision();
        contentDigest = newer.contentDigest();
        if (!deliveryHolds) {
            delivery = null;
        }
    }

    /**
     * Stores the one delivery of this checkout, replacing any earlier choice (RULE-8, D21).
     *
     * @param choice the method with its configured price and its one destination
     */
    void chooseDelivery(DeliveryChoice choice) {
        Objects.requireNonNull(choice, "choice");
        ensureStateIs(CheckoutState.open);
        delivery = choice;
    }

    /**
     * Stores the recipient, replacing it whole — no partial edit exists (element 05 §Behaviour).
     *
     * @param saved the recipient and its invoicing half, as the page sent them
     */
    void saveRecipient(Recipient saved) {
        Objects.requireNonNull(saved, "recipient");
        ensureStateIs(CheckoutState.open);
        recipient = saved;
    }

    /**
     * Freezes the composed order and the amount the payment confirmation confirmed — {@code open → confirmed} (RULE-13).
     *
     * <p>The caller reaches this only after the guard and the payment confirmation passed, in that order (RULE-9), and passes the
     * order it composed with its {@code orderHash} and its {@code placedAt}. On a checkout that already froze one nothing is
     * rewritten: the stored body, hash and instant stand, so the retry re-sends what fulfilment already may hold (RULE-12).
     *
     * @param orderHash the identity of the composed order, minted with {@code placedAt} (element 06 RULE-1)
     * @param orderBody the composed order exactly as it is re-sent
     * @param placedAt  the instant the guarded action passed (element 06 RULE-11)
     * @param paidTotal the amount the confirmation answered, stored and never recomputed (D28)
     */
    void confirm(String orderHash, String orderBody, Instant placedAt, Money paidTotal) {
        Objects.requireNonNull(orderHash, "orderHash");
        Objects.requireNonNull(orderBody, "orderBody");
        Objects.requireNonNull(placedAt, "placedAt");
        Objects.requireNonNull(paidTotal, "paidTotal");
        if (state != CheckoutState.open) {
            return;
        }
        this.orderHash = orderHash;
        this.orderBody = orderBody;
        this.placedAt = placedAt;
        this.paidTotal = paidTotal;
        state = CheckoutState.confirmed;
    }

    /**
     * Records fulfilment's answer and reaches the terminal state — {@code confirmed → ordered} (RULE-13).
     *
     * <p>Fulfilment's reference and its own state are both stored, because the {@code 200 duplicate} replay body carries them
     * without a second call (element 12). A second acceptance of the same order changes nothing: there is one order per checkout,
     * and {@code ordered} is irreversible (RULE-10, RULE-12).
     *
     * @param processingId    fulfilment's own reference, verbatim
     * @param fulfilmentState fulfilment's own first state, verbatim — never mapped onto this state set
     */
    void markOrdered(String processingId, String fulfilmentState) {
        Objects.requireNonNull(processingId, "processingId");
        Objects.requireNonNull(fulfilmentState, "fulfilmentState");
        if (state == CheckoutState.ordered) {
            return;
        }
        ensureStateIs(CheckoutState.confirmed);
        this.processingId = processingId;
        this.fulfilmentState = fulfilmentState;
        state = CheckoutState.ordered;
    }

    /**
     * Discards the frozen order and returns the checkout to {@code open} — the one back-edge of the state set (RULE-13, D38).
     *
     * <p>Only a <em>definite</em> fulfilment refusal performs it: nothing was accepted, so nothing may be re-sent and the customer
     * repairs the data. The four fields the freeze wrote are cleared, {@code paid_total} with them because the read answers
     * {@code paidTotal: null} exactly while the checkout is {@code open}; the recipient and the delivery stay, because they are
     * what the customer entered and what the next attempt re-uses. An {@code ordered} checkout refuses it (RULE-10).
     */
    void release() {
        if (state == CheckoutState.open) {
            return;
        }
        ensureStateIs(CheckoutState.confirmed);
        state = CheckoutState.open;
        orderBody = null;
        orderHash = null;
        placedAt = null;
        paidTotal = null;
    }

    /**
     * Reads the checkout as the immutable snapshot the repository stores.
     *
     * @return the state every read and every later retry is answered from
     */
    CheckoutProcess toSnapshot() {
        return new CheckoutProcess(checkoutId, handover, state, revision, contentDigest, delivery, recipient,
                orderBody, orderHash, placedAt, paidTotal, processingId, fulfilmentState);
    }

    private String basketId() {
        return handover.basketId();
    }

    private void ensureStateIs(CheckoutState required) {
        if (state != required) {
            throw new ShoppingException(ShoppingException.Error.CHECKOUT_NOT_OPEN, basketId(), state);
        }
    }

    private void ensureNotOlderThanTheHeldRevision(Handover newer) {
        if (newer.revision() < revision) {
            throw new ShoppingException(ShoppingException.Error.HANDOVER_STALE, basketId(), newer.revision(), revision);
        }
    }
}
