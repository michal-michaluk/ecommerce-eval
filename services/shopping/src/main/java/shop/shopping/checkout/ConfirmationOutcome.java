package shop.shopping.checkout;

import java.util.List;
import java.util.Objects;

import shop.shopping.error.ShoppingException;

sealed interface ConfirmationOutcome {

    record Accepted(CheckoutView.Confirmation confirmation, boolean created) implements ConfirmationOutcome {

        public Accepted {
            Objects.requireNonNull(confirmation, "confirmation");
        }
    }

    record NotReady(GuardVerdict verdict) implements ConfirmationOutcome {

        public NotReady {
            Objects.requireNonNull(verdict, "verdict");
            if (verdict.allowed()) {
                throw new IllegalArgumentException("a checkout that is ready is never answered as not ready");
            }
        }
    }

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

    static ConfirmationOutcome accepted(CheckoutView.Confirmation confirmation, boolean created) {
        return new Accepted(confirmation, created);
    }

    static ConfirmationOutcome notReady(GuardVerdict verdict) {
        return new NotReady(verdict);
    }

    static ConfirmationOutcome refused(ShoppingException failure) {
        return failure.error() == ShoppingException.Error.FULFILMENT_REFUSED
                ? new Refused(failure.error(), codeOf(failure), missingOf(failure))
                : new Refused(failure.error(), null, null);
    }

    private static String codeOf(ShoppingException failure) {
        return failure.details().stream()
                .filter(String.class::isInstance)
                .map(String.class::cast)
                .findFirst()
                .orElse(null);
    }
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
