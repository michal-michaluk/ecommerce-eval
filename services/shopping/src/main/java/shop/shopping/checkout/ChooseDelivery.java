package shop.shopping.checkout;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

record ChooseDelivery(
        @NotBlank(message = "a delivery choice names the method it chooses") String methodCode,
        @Valid @NotNull(message = "a delivery choice names the destination it delivers to") Location location) {

    record Location(
            @NotNull(message = "a destination is a PICKUP_POINT or an ADDRESS") Kind kind,
            String pointId) {
    }

    enum Kind {
        PICKUP_POINT,
        ADDRESS
    }
}
