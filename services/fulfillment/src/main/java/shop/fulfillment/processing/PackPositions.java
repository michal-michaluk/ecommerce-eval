package shop.fulfillment.processing;

import jakarta.validation.constraints.NotEmpty;

import java.util.List;

record PackPositions(@NotEmpty List<String> productNumbers) {

    PackPositions {
        productNumbers = productNumbers == null ? null : List.copyOf(productNumbers);
    }
}
