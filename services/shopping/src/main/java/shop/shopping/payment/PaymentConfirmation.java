package shop.shopping.payment;

import java.util.Objects;

import shop.shopping.money.Money;

/**
 * The three facts a payment service states about one checkout, and nothing beside them (element 07 §Definition, D22).
 *
 * <p>It is <em>derived</em>: the customer chooses nothing here (D2), nobody edits it, nothing freezes it and it has no state of
 * its own (RULE-6). Only {@code method} crosses into the order, verbatim as {@code payment.methodCode} (element 06 RULE-8,
 * element 07 RULE-2); {@code id} stays behind as the record of the confirmation and {@code amount} is compared with the
 * checkout total and kept beside it, never sent on.
 *
 * <p>Both codes are opaque and non-blank: a blank {@code method} would produce an order fulfilment refuses with
 * {@code 422 ORDER_INCOMPLETE} ({@code Payment.java:13-15}), so it is refused here as the port's contract violation and never
 * passed on. {@code amount} is fine units in one currency, non-negative by {@link Money}'s own rule (RULE-1).
 *
 * @param id     the payment service's own id, opaque and non-blank, minted by whatever answered (D22)
 * @param method the method the payment was made with, opaque and non-blank, the one field the order carries (RULE-2)
 * @param amount what the service confirmed, in fine units of its currency (D28)
 */
public record PaymentConfirmation(String id, String method, Money amount) {

    public PaymentConfirmation {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("a payment confirmation carries no id");
        }
        if (method == null || method.isBlank()) {
            throw new IllegalArgumentException("payment " + id + " carries no method, the order would be incomplete");
        }
        Objects.requireNonNull(amount, "amount");
    }
}
