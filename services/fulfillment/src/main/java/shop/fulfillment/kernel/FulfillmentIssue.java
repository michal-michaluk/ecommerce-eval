package shop.fulfillment.kernel;

import lombok.Builder;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

@Builder(toBuilder = true)
public record FulfillmentIssue(
        IssueId issueId,
        OrderProcessingId processingId,
        String kind,
        String productNumber,
        String reportedBy,
        Instant reportedAt,
        Instant closedAt) {

    public FulfillmentIssue {
        Objects.requireNonNull(issueId, "issueId");
        Objects.requireNonNull(processingId, "processingId");
        Objects.requireNonNull(reportedAt, "reportedAt");
        ensurePresent(kind, "kind");
        ensurePresent(productNumber, "productNumber");
        ensurePresent(reportedBy, "reportedBy");
    }

    public boolean isOpen() {
        return closedAt == null;
    }

    public FulfillmentIssue close(Instant at) {
        return toBuilder().closedAt(at).build();
    }

    private static void ensurePresent(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new FulfillmentException(FulfillmentException.Error.ISSUE_INCOMPLETE, List.of(name));
        }
    }
}
