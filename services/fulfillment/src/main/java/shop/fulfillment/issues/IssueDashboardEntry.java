package shop.fulfillment.issues;

import java.time.Duration;
import java.time.Instant;

record IssueDashboardEntry(
        String processingId,
        String orderState,
        String assignee,
        String issueId,
        String kind,
        Product product,
        String reportedBy,
        Instant reportedAt,
        long ageSeconds) {

    record Product(String productNumber, String name) {
    }

    static IssueDashboardEntry ofNullable(IssueDashboardProjection.IssueRow issue,
                                          IssueDashboardProjection.OrderRow order,
                                          String productName, Instant now) {
        if (order == null || order.state() == null) {
            return null;
        }
        return new IssueDashboardEntry(order.processingId(), order.state(), order.assignee(),
                issue.issueId(), issue.kind(), new Product(issue.productNumber(), productName),
                issue.reportedBy(), issue.reportedAt(),
                Math.max(0, Duration.between(issue.reportedAt(), now).toSeconds()));
    }
}
