package shop.shopping.checkout;

import java.util.Objects;

import shop.shopping.money.Money;
import shop.shopping.error.ShoppingException;
import shop.shopping.payment.PaymentConfirmation;
import shop.shopping.payment.PaymentRequest;

/**
 * Element 07's {@link PaymentConfirmations} as this increment has it: the fixture that stands in for a payment provider nobody
 * has contracted yet, and the fault injector DoD22a–c need (D15, D46).
 *
 * <p>It answers <strong>deterministically</strong> (RULE-8): {@code id} is derived from {@code checkoutId} alone — no clock, no
 * random source, no per-process state — {@code method} is the configured code and {@code amount} is echoed from the request in
 * the request's currency. The same request therefore answers literally the same confirmation, run after run and process after
 * process, which is what makes a retry the same payment (D36, RULE-6) and a test's equality assertion meaningful. The id is
 * eight hex digits of the checkout's own hash, so two distinct checkouts may collide: it is a fixture's derivation, not a
 * provider's identity scheme, and element 11 never puts it on the wire.
 *
 * <p>{@code checkout.payment.fault} decides how it answers, and the three failures it can be told to produce are three distinct
 * refusals, never a guess (D46): {@code unavailable} raises {@code PAYMENT_UNAVAILABLE} with no answer at all,
 * {@code declined} raises {@code PAYMENT_DECLINED} and {@code amount-mismatch} answers the request amount plus
 * {@value #AMOUNT_MISMATCH_DELTA} fine units — the DoD22c example, {@code 166880} against a {@code 164880} total — so the
 * caller's exact comparison has something to refuse — while a total the fine unit cannot grow by that much is refused with
 * {@code AMOUNT_OUT_OF_RANGE} instead of wrapping. No comparison, no tolerance and no rounding happens here: that gate is
 * element 11 §4 step 5 (D28).
 *
 * <p>Two defects are refused instead of answered. A missing or blank {@code checkout.payment.method-code} is refused while the
 * bean is created, because a hardcoded provider method name is exactly what D9's configuration replaced (Q-07-2, RULE-8); a
 * fault value nobody declared is refused the same way, so a typo cannot silently fall back to a normal payment. A currency the
 * fine unit cannot hold is refused by {@link Money}'s own constant, and no currency is ever converted — the answer is in the
 * request's currency or it does not exist (RULE-3, D28).
 */
final class FixturePaymentConfirmations implements PaymentConfirmations {

    /** How much more than the request {@code amount-mismatch} confirms: {@code 166880} against a {@code 164880} total (DoD22c). */
    static final long AMOUNT_MISMATCH_DELTA = 2000;

    private static final String PAYMENT_ID = "PAY-";

    private final String method;
    private final Fault fault;

    /**
     * The fixture a deployment states.
     *
     * @param methodCode the method the confirmation names, from {@code checkout.payment.method-code} (Q-07-2)
     * @param fault      one of {@code none}, {@code unavailable}, {@code declined}, {@code amount-mismatch} (D46)
     */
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

    /** The mismatched answer's amount — another amount, or the one refusal of a total the fine unit cannot grow (D28). */
    private static long plusDelta(PaymentRequest request) {
        try {
            return Math.addExact(request.amount(), AMOUNT_MISMATCH_DELTA);
        } catch (ArithmeticException beyondTheFineUnit) {
            throw new ShoppingException(ShoppingException.Error.AMOUNT_OUT_OF_RANGE,
                    beyondTheFineUnit, request.amount(), request.currency());
        }
    }

    /**
     * The id derived from the checkout alone — the same checkout is answered with the same id in every run and every process,
     * because {@code String.hashCode} is specified by the language, so neither a clock nor a random source is needed.
     */
    private static String idOf(String checkoutId) {
        return PAYMENT_ID + Integer.toUnsignedString(checkoutId.hashCode(), 16);
    }

    /** The four answers {@code checkout.payment.fault} may state (D46); anything else is a configuration defect. */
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
