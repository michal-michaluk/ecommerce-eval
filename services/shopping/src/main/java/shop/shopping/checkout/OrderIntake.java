package shop.shopping.checkout;

import shop.shopping.order.Intake;
import shop.shopping.order.Order;

/**
 * Element 12 §Port: the handover of the finished order to fulfilment — the crossing that makes the purchase a company
 * obligation, declared here and answered by {@link FulfilmentOrderIntakeClient} beside it.
 *
 * <p>It is this slice's own secondary port, package-private for the same reason {@link OfferSnapshotRead} and
 * {@link PaymentConfirmations} are (D57): the checkout declares what it needs and this slice provides it, so nothing outside
 * {@code shop.shopping.checkout} may name it and no other context gains a contract it never signed. The far side is real and
 * deployed, so this increment builds the port <strong>and</strong> its HTTP adapter (element 12 §Increment).
 *
 * <p><strong>Exactly one operation, called once per confirm.</strong> The order is immutable (element 06 RULE-2) and fulfilment
 * re-validates nothing, so there is no amend, no cancel and no status poll here: a second order is a new {@link Order} with a new
 * {@code orderHash}. The call blocks the customer's request — there is no queue, no callback and no scheduled retry, because
 * fulfilment D9 fixes HTTP and nothing else (element 12 §Timeout, blocking and retries).
 *
 * <p><strong>Two refusals and no third.</strong> Each one is a different checkout outcome, so the port states them in its own
 * vocabulary and no caller reads a status code (D38):
 *
 * <ul>
 *   <li>{@code FULFILMENT_REFUSED} — fulfilment looked at the order and accepted nothing ({@code ORDER_INCOMPLETE} with the
 *       components it named, {@code ORDER_HASH_CONFLICT}, or {@code REQUEST_REJECTED} for any other {@code 4xx}): the checkout
 *       returns to {@code open} and the customer repairs the data;</li>
 *   <li>{@code FULFILMENT_UNAVAILABLE} — a timeout, a {@code 5xx}, or our own credential rejected with {@code 401}/{@code 403}:
 *       the outcome is unknown, or the fault is ours and not the customer's, so the checkout stays {@code confirmed} and only an
 *       identical retry is allowed (the one carve-out from D38, §Why a refusal is split in two).</li>
 * </ul>
 *
 * <p>{@code CHECKOUT_FROZEN} is not a refusal of this port: {@code accept} only ever runs for a checkout whose order is already
 * frozen and stored, so a handover that arrives while the checkout is {@code confirmed} or {@code ordered} is refused earlier,
 * by the intake port ({@link CheckoutProcess}, D29).
 */
interface OrderIntake {

    /**
     * Hands one finished order to fulfilment, once, and answers what it said about it.
     *
     * @param order the frozen order, byte-identical on every retry of the same checkout (element 12 §Idempotency)
     * @return fulfilment's own processing, its state and whether this call created it
     */
    Intake accept(Order order);
}
