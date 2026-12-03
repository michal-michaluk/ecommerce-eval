package shop.shopping.checkout;

import shop.shopping.payment.PaymentConfirmation;
import shop.shopping.payment.PaymentRequest;

/**
 * Element 07 §The port: the checkout declares the confirmation it needs, an adapter in this slice answers it (D15).
 *
 * <p>Package-private on purpose, the same shape and the same reasoning as the basket's {@code OfferCatalog} (D57): this slice
 * declares the port and this slice implements it, so nothing outside {@code shop.shopping.checkout} may name it and no other
 * context gains a contract it never signed. It is a <em>secondary port</em>, not a contract port — the fake behind it in this
 * increment is replaced by a real payment adapter without this interface moving (D15).
 *
 * <p>Exactly one operation. There is no refund, no cancel, no status poll and no callback in this increment (D2 deferred the
 * provider): an operation the checkout has no use for would be a seam nobody tests.
 *
 * <p>Two failures and one refusal are all it can state, and they stay distinguishable because their wire codes differ. An
 * <strong>unavailable</strong> service raises {@code PAYMENT_UNAVAILABLE} — no answer at all, never a fabricated confirmation. A
 * <strong>declined</strong> payment raises {@code PAYMENT_DECLINED} — an answer that the payment did not happen. A confirmed
 * amount that is not the requested total is <em>not</em> this port's refusal: it is the exact fine-unit comparison at element 11
 * §4 step 5 (D28), so nothing here rounds, tolerates or hides it.
 */
interface PaymentConfirmations {

    /**
     * Asks the payment service to confirm one checkout, once.
     *
     * @param request the checkout, the total and the currency — three members and no fourth (D36)
     * @return the three facts the service states, never a guess
     */
    PaymentConfirmation confirm(PaymentRequest request);
}
