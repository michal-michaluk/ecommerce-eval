package shop.shopping.payment;

/**
 * What the checkout asks a payment service about one checkout — three members and no fourth (element 07 §The port, D36).
 *
 * <p>{@code checkoutId} <strong>doubles as the provider-side idempotency reference</strong>: a repeated request for one checkout
 * and one amount is one payment, never a second charge (D36, element 03 RULE-13). The reference is scoped to the amount it was
 * given for, so a re-priced checkout is a new request under the same reference and is payable again (RULE-7). No customer data,
 * no recipient, no basket content, no method and no return URL travels with it, because the provider is deferred while the
 * charge is real (D2, RULE-4).
 *
 * <p>The amount is the re-priced {@code totalWithDelivery} in this repo's fine unit — a {@code long} in tenths of a grosz
 * (D28, basket D34) — and the currency is the checkout's one currency. Nothing is converted, rounded or tolerated here: a
 * request that names no checkout has no idempotency reference and a request that names no currency names no money, and both are
 * refused before any adapter sees them. Whether the currency carries a fine unit is {@code Money}'s own rule and is decided
 * where the answer is built ({@code CURRENCY_UNSUPPORTED}), never by a conversion here.
 *
 * @param checkoutId the checkout this payment is for, and the idempotency reference the provider keys on (D36)
 * @param amount     the total to be paid, in fine units of {@code currency} (D28)
 * @param currency   the checkout's one currency, an ISO-4217 code with a decimal scale (D21)
 */
public record PaymentRequest(String checkoutId, long amount, String currency) {

    public PaymentRequest {
        if (checkoutId == null || checkoutId.isBlank()) {
            throw new IllegalArgumentException("a payment request names no checkoutId, so it has no idempotency reference");
        }
        if (currency == null || currency.isBlank()) {
            throw new IllegalArgumentException("a payment request for checkout " + checkoutId + " names no currency");
        }
    }
}
