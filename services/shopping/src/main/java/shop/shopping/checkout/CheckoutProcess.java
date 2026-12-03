package shop.shopping.checkout;

import java.time.Instant;
import java.util.Objects;

import shop.shopping.customer.Recipient;
import shop.shopping.delivery.DeliveryChoice;
import shop.shopping.handover.Handover;
import shop.shopping.money.Money;

/**
 * The checkout as it is read and as it is stored (element 03, element 15 §Change list): the accepted handover, the two decisions
 * the customer took, the frozen order and fulfilment's answer.
 *
 * <p>It carries no behaviour — the {@link CheckoutProcessEditor} decides, the snapshot answers. Two facts are derived rather
 * than stored twice: the basket it is keyed by and the customer that owns it are the handover's own, because the handover is the
 * only way a checkout comes into existence (RULE-2) and a second copy could disagree with it.
 *
 * <p>The guard's verdict is deliberately <strong>not</strong> here: it is computed on every read while {@code open} and is never
 * stored (D27, DoD28), so no column, no field and no record component holds it.
 *
 * @param checkoutId       the identity minted once for the handover, stable across revisions (RULE-1, D25)
 * @param handover         the accepted payload — the rows, the totals and the estimate, a snapshot and never a claim (RULE-5)
 * @param state            which of the three states the checkout is in (RULE-13, D25)
 * @param revision         the revision of the handover it holds, which is what makes a stale one refusable (RULE-3)
 * @param contentDigest    the identity of that handover, which a repeat is recognised by (RULE-4, D41)
 * @param delivery         the one chosen method, absent until {@code ChooseDelivery} (RULE-8, D21)
 * @param recipient        the one recipient, absent until {@code SaveRecipient} and kept across a re-price (RULE-7, D24)
 * @param orderBody        the composed order exactly as it is re-sent, absent until the freeze (RULE-12)
 * @param orderHash        the identity of that order, minted once with {@code placedAt} and never recomputed (RULE-12)
 * @param placedAt         the instant the guarded action passed, minted once and reused by every retry (element 06 RULE-11)
 * @param paidTotal        the amount the payment confirmation confirmed, so a read after a restart answers it (D28, element 15)
 * @param processingId     fulfilment's own reference, absent until it accepted the order (element 12)
 * @param fulfilmentState  fulfilment's own first state — {@code pending} is not the checkout's {@code ordered} (element 15)
 */
record CheckoutProcess(
        String checkoutId,
        Handover handover,
        CheckoutState state,
        long revision,
        String contentDigest,
        DeliveryChoice delivery,
        Recipient recipient,
        String orderBody,
        String orderHash,
        Instant placedAt,
        Money paidTotal,
        String processingId,
        String fulfilmentState) {

    CheckoutProcess {
        Objects.requireNonNull(checkoutId, "checkoutId");
        Objects.requireNonNull(handover, "handover");
        Objects.requireNonNull(state, "state");
        Objects.requireNonNull(contentDigest, "contentDigest");
    }

    /** The basket this checkout is keyed by — one checkout per basket, ever (RULE-1, basket D32). */
    String basketId() {
        return handover.basketId();
    }

    /** The customer that owns it, read off the handover the basket composed for them (element 11 §Ownership). */
    String customerId() {
        return handover.customerId();
    }

    /** The one currency every amount of this checkout is in (RULE-6). */
    String currency() {
        return handover.currency();
    }
}
