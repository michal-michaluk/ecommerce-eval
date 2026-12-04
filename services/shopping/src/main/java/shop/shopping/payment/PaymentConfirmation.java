package shop.shopping.payment;

import java.util.Objects;

import shop.shopping.money.Money;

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
