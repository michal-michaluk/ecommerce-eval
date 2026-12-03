package shop.shopping.checkout;

import java.util.Optional;

import shop.shopping.customer.Recipient;

/**
 * The customer's last used recipient, keyed by {@code customerId} — D14's "reused on the next visit", and element 05 RULE-1's
 * second key beside the {@link CheckoutProcessRepository}'s basket.
 *
 * <p>Both keys are needed because the basket a checkout hangs on is archived by the order (D23) and a new basket would otherwise
 * start with an empty form. It is a checkout-owned store, not a CRM one: the CRM is one optional source of a prefill and never the
 * owner (D11, D14). It is written only by the {@code ordered} transition, in the same transaction (D42) — a checkout released to
 * {@code open} by a definite fulfilment refusal therefore leaves no recipient behind for an order that never existed (D38).
 *
 * <p>One row per customer, upserted: the {@code ordered} retry of a checkout writes none a second time and the next order
 * replaces the recipient the customer edited.
 */
interface LastRecipientStore {

    Optional<Recipient> recipientOf(String customerId);

    void remember(String customerId, Recipient recipient);
}
