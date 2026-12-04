package shop.fulfillment.processing;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

record ScanPosition(@NotNull @Pattern(regexp = "picked") String confirmation) {
}
