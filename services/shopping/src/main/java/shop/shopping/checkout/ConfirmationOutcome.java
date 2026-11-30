package shop.shopping.checkout;

import java.util.List;
import java.util.Objects;

import shop.shopping.kernel.ShoppingException;

/**
 * What one confirm answered, in the three shapes element 11 §4 allows a caller to render: an order exists, the guard refused, or
 * fulfilment did not accept it.
 *
 * <p><strong>Two refusals are answers, not errors.</strong> Element 10 rule 5 forbids a guard verdict from raising a
 * {@code ShoppingException}, so {@code 422 CHECKOUT_NOT_READY} is carried here and rendered by the controller from the verdict it
 * already holds. The same holds for the two fulfilment outcomes: a definite refusal releases the checkout to {@code open} and an
 * unavailable fulfilment leaves it {@code confirmed} (D38, element 03 RULE-13) — both are decisions the one transaction must
 * <em>commit</em>, so neither may leave as an exception, which would roll the release or the freeze back (element 11 §4 step 6).
 *
 * <p>Everything a confirm raises <strong>before</strong> the freeze — {@code 409 HANDOVER_STALE}, {@code 422 PRICE_CHANGED},
 * {@code 503 PAYMENT_UNAVAILABLE}, {@code 422 PAYMENT_DECLINED}, {@code 422 PAYMENT_AMOUNT_MISMATCH} — is not here: it changed
 * nothing, so it stays the {@link ShoppingException} the service raises and the one advice maps (element 11 §Error advice).
 */
sealed interface ConfirmationOutcome {

    /**
     * An order exists — {@code 201} for the call that created it and {@code 200} for every repeat (element 11 §4, RULE-12).
     *
     * @param confirmation the confirmation page's whole content
     * @param created      whether this call created the order, which is what the status states
     */
    record Accepted(CheckoutView.Confirmation confirmation, boolean created) implements ConfirmationOutcome {

        public Accepted {
            Objects.requireNonNull(confirmation, "confirmation");
        }
    }

    /**
     * Element 10 refused the content, so nothing was composed, nothing was paid and {@code placedAt} was not minted (D49).
     *
     * @param verdict the refused verdict, whose {@code reasons[]} and {@code missing[]} the controller renders as a {@code 422}
     */
    record NotReady(GuardVerdict verdict) implements ConfirmationOutcome {

        public NotReady {
            Objects.requireNonNull(verdict, "verdict");
            if (verdict.allowed()) {
                throw new IllegalArgumentException("a checkout that is ready is never answered as not ready");
            }
        }
    }

    /**
     * Fulfilment did not accept the order — a definite refusal, which released the checkout to {@code open}, or an unknown
     * outcome, which left it {@code confirmed} (D38).
     *
     * @param error   {@code FULFILMENT_REFUSED} for the definite refusal, {@code FULFILMENT_UNAVAILABLE} for the unknown one
     * @param code    fulfilment's own code on a refusal — {@code ORDER_INCOMPLETE}, {@code ORDER_HASH_CONFLICT},
     *                {@code REQUEST_REJECTED} — and {@code null} when it did not answer
     * @param missing the order parts fulfilment named, empty when it named none
     */
    record Refused(ShoppingException.Error error, String code, List<String> missing) implements ConfirmationOutcome {

        public Refused {
            Objects.requireNonNull(error, "error");
            if (error != ShoppingException.Error.FULFILMENT_REFUSED
                    && error != ShoppingException.Error.FULFILMENT_UNAVAILABLE) {
                throw new IllegalArgumentException(error + " is not a fulfilment outcome of the handover");
            }
            missing = missing == null ? List.of() : List.copyOf(missing);
        }
    }

    /**
     * An order exists and was accepted — {@code 201} when this call is the one that created it.
     *
     * @param confirmation the confirmation page's whole content
     * @param created      whether this call created the order
     * @return the accepting answer the controller renders with {@code 201} or {@code 200}
     */
    static ConfirmationOutcome accepted(CheckoutView.Confirmation confirmation, boolean created) {
        return new Accepted(confirmation, created);
    }

    /**
     * Element 10 refused at step 4, so the checkout stays {@code open} with everything the customer entered (RULE-9, RULE-13).
     *
     * @param verdict the refused verdict, carried unchanged to the wire
     * @return the answer the controller renders as {@code 422 CHECKOUT_NOT_READY}
     */
    static ConfirmationOutcome notReady(GuardVerdict verdict) {
        return new NotReady(verdict);
    }

    /**
     * The handover port's own refusal, in its own vocabulary — read off the failure's details, never re-derived (element 12 §Answers).
     * An unavailable fulfilment names no code and no component, so only a definite refusal is read for them.
     *
     * @param failure {@code FULFILMENT_REFUSED} carrying its code and components, or {@code FULFILMENT_UNAVAILABLE}
     * @return the answer the controller renders as {@code 502} or {@code 503}
     */
    static ConfirmationOutcome refused(ShoppingException failure) {
        return failure.error() == ShoppingException.Error.FULFILMENT_REFUSED
                ? new Refused(failure.error(), codeOf(failure), missingOf(failure))
                : new Refused(failure.error(), null, null);
    }

    /** Fulfilment's code is the first string detail its refusal carries; an unavailable fulfilment carries none. */
    private static String codeOf(ShoppingException failure) {
        return failure.details().stream()
                .filter(String.class::isInstance)
                .map(String.class::cast)
                .findFirst()
                .orElse(null);
    }
    /** The order parts a refusal names — the first list detail, empty when it named none. */
    private static List<String> missingOf(ShoppingException failure) {
        return failure.details().stream()
                .filter(List.class::isInstance)
                .map(ConfirmationOutcome::componentsOf)
                .findFirst()
                .orElse(List.of());
    }

    @SuppressWarnings("unchecked")
    private static List<String> componentsOf(Object detail) {
        return (List<String>) detail;
    }
}
