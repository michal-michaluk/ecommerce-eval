package shop.shopping.order;

import shop.shopping.error.ShoppingException;

/**
 * How the order is paid for — one opaque method code and nothing beside it (element 06 §Instance A, D22, {@code Payment.java} on
 * the receiving side).
 *
 * <p>The code is the {@code PaymentConfirmation}'s {@code method} and only that (element 07 RULE-2, D22): the confirmation's own
 * {@code id} stays behind as the record of the payment and its {@code amount} is money, which the order never carries (RULE-5).
 *
 * @param methodCode the method the payment was made with, opaque and non-blank
 */
public record OrderPayment(String methodCode) {

    public OrderPayment {
        if (methodCode == null || methodCode.isBlank()) {
            throw new ShoppingException(ShoppingException.Error.ORDER_INCOMPLETE, "payment.methodCode");
        }
    }
}
