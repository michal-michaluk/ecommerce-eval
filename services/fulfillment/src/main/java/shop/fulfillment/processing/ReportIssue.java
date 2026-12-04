package shop.fulfillment.processing;

import jakarta.validation.constraints.NotBlank;

record ReportIssue(@NotBlank String kind, @NotBlank String productNumber) {
}
