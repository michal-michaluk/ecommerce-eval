package shop.shopping.checkout;

import java.util.Objects;

import shop.shopping.money.Money;
import shop.shopping.error.ShoppingException;
import shop.shopping.payment.PaymentConfirmation;
import shop.shopping.payment.PaymentRequest;

final class FixturePaymentConfirmations implements PaymentConfirmations {

    static final long AMOUNT_MISMATCH_DELTA = 2000;

    private static final String PAYMENT_ID = "PAY-";

    private final String method;
    private final Fault fault;

    FixturePaymentConfirmations(String methodCode, String fault) {
        if (methodCode == null || methodCode.isBlank()) {
            throw new IllegalArgumentException("checkout.payment states no method-code");
        }
        this.method = methodCode;
        this.fault = Fault.of(fault);
    }

    @Override
    public PaymentConfirmation confirm(PaymentRequest request) {
        Objects.requireNonNull(request, "request");
        return switch (fault) {
            case none -> answering(request, request.amount());
            case amountMismatch -> answering(request, plusDelta(request));
            case unavailable -> throw new ShoppingException(
                    ShoppingException.Error.PAYMENT_UNAVAILABLE, request.checkoutId());
            case declined -> throw new ShoppingException(ShoppingException.Error.PAYMENT_DECLINED);
        };
    }

    private PaymentConfirmation answering(PaymentRequest request, long amount) {
        return new PaymentConfirmation(idOf(request.checkoutId()), method, new Money(amount, request.currency()));
    }

    private static long plusDelta(PaymentRequest request) {
        try {
            return Math.addExact(request.amount(), AMOUNT_MISMATCH_DELTA);
        } catch (ArithmeticException beyondTheFineUnit) {
            throw new ShoppingException(ShoppingException.Error.AMOUNT_OUT_OF_RANGE,
                    beyondTheFineUnit, request.amount(), request.currency());
        }
    }

    private static String idOf(String checkoutId) {
        return PAYMENT_ID + Integer.toUnsignedString(checkoutId.hashCode(), 16);
    }

    private enum Fault {
        none("none"),
        unavailable("unavailable"),
        declined("declined"),
        amountMismatch("amount-mismatch");

        private final String configured;

        Fault(String configured) {
            this.configured = configured;
        }

        static Fault of(String configured) {
            for (Fault fault : values()) {
                if (fault.configured.equals(configured)) {
                    return fault;
                }
            }
            throw new IllegalArgumentException("checkout.payment states fault " + configured
                    + ", known are none, unavailable, declined, amount-mismatch");
        }
    }
}
