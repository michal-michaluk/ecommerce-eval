package shop.shopping.payment;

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
