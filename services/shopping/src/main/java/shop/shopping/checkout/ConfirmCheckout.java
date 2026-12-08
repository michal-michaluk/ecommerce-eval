package shop.shopping.checkout;

import jakarta.validation.constraints.NotNull;

record ConfirmCheckout(
        @NotNull(message = "a confirmation states the revision the page was rendered from") Long revision) {
}
