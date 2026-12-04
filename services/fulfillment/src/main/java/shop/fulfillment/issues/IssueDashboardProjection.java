package shop.fulfillment.issues;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.context.event.EventListener;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import shop.fulfillment.kernel.DomainEvent;
import shop.fulfillment.kernel.Order;
import shop.fulfillment.kernel.OrderLine;
import shop.fulfillment.kernel.ProcessingState;

@Component
@Transactional
class IssueDashboardProjection {

    private final IssueRows issues;
    private final OrderRows orders;
    private final Clock clock;

    IssueDashboardProjection(IssueRows issues, OrderRows orders, Clock clock) {
        this.issues = issues;
        this.orders = orders;
        this.clock = clock;
    }

    @EventListener
    public void handle(DomainEvent.OrderProcessingStarted started) {
        orders.save(orderRowOf(started.processingId().value()).startedWith(started.order()));
    }

    @EventListener
    public void handle(DomainEvent.EmployeeAssigned assigned) {
        orders.save(orderRowOf(assigned.processingId().value()).assignedTo(assigned.assignee()));
    }

    @EventListener
    public void handle(DomainEvent.IssueReported reported) {
        issues.save(issueRowOf(reported.issueId().value()).reported(reported));
    }

    @EventListener
    public void handle(DomainEvent.HoldPlaced hold) {
        orders.save(orderRowOf(hold.processingId().value()).held());
    }

    @EventListener
    public void handle(DomainEvent.OrderResumed resumed) {
        orders.save(orderRowOf(resumed.processingId().value()).resumed(resumed.state().wireName()));
        closeEveryIssueOf(resumed.processingId().value());
    }

    @Transactional(readOnly = true)
    public List<IssueDashboardEntry> findOpen() {
        List<IssueRow> open = issues.findAllByClosedAtIsNullOrderByReportedAtAscIssueIdAsc();
        return byOrder(open, ordersOf(open), clock.instant()).values().stream()
                .flatMap(List::stream)
                .filter(Objects::nonNull)
                .toList();
    }

    private void closeEveryIssueOf(String processingId) {
        Instant closedAt = clock.instant();
        issues.findAllByProcessingIdAndClosedAtIsNull(processingId)
                .forEach(issue -> issues.save(issue.closedAt(closedAt)));
    }

    private Map<String, List<IssueDashboardEntry>> byOrder(List<IssueRow> open, Map<String, OrderRow> ordersById,
                                                          Instant now) {
        Map<String, List<IssueDashboardEntry>> byOrder = new LinkedHashMap<>();
        open.forEach(issue -> byOrder
                .computeIfAbsent(issue.processingId(), processingId -> new ArrayList<>())
                .add(entryOf(issue, ordersById.get(issue.processingId()), now)));
        return byOrder;
    }

    private Map<String, OrderRow> ordersOf(List<IssueRow> open) {
        List<String> processingIds = open.stream().map(IssueRow::processingId).distinct().toList();
        return orders.findAllById(processingIds).stream()
                .collect(Collectors.toMap(OrderRow::processingId, order -> order));
    }

    private static IssueDashboardEntry entryOf(IssueRow issue, OrderRow order, Instant now) {
        return IssueDashboardEntry.ofNullable(issue, order, order == null ? null : order.lineName(issue.productNumber()),
                now);
    }

    private IssueRow issueRowOf(String issueId) {
        return issues.findById(issueId).orElseGet(() -> new IssueRow(issueId));
    }

    private OrderRow orderRowOf(String processingId) {
        return orders.findById(processingId).orElseGet(() -> new OrderRow(processingId));
    }

    interface IssueRows extends JpaRepository<IssueRow, String> {

        List<IssueRow> findAllByClosedAtIsNullOrderByReportedAtAscIssueIdAsc();

        List<IssueRow> findAllByProcessingIdAndClosedAtIsNull(String processingId);
    }

    interface OrderRows extends JpaRepository<OrderRow, String> {
    }

    @Entity
    @DynamicUpdate
    @Table(name = "issue_dashboard")
    static class IssueRow {

        @Id
        @Column(name = "issue_id")
        private String issueId;
        @Version
        private long version;
        @Column(name = "processing_id")
        private String processingId;
        @Column(name = "kind")
        private String kind;
        @Column(name = "product_number")
        private String productNumber;
        @Column(name = "reported_by")
        private String reportedBy;
        @Column(name = "reported_at")
        private Instant reportedAt;
        @Column(name = "closed_at")
        private Instant closedAt;

        protected IssueRow() {
        }

        IssueRow(String issueId) {
            this.issueId = issueId;
        }

        IssueRow reported(DomainEvent.IssueReported reported) {
            this.processingId = reported.processingId().value();
            this.kind = reported.kind();
            this.productNumber = reported.productNumber();
            this.reportedBy = reported.reportedBy();
            this.reportedAt = reported.reportedAt();
            return this;
        }

        String issueId() {
            return issueId;
        }

        String processingId() {
            return processingId;
        }

        String kind() {
            return kind;
        }

        String productNumber() {
            return productNumber;
        }

        String reportedBy() {
            return reportedBy;
        }

        Instant reportedAt() {
            return reportedAt;
        }

        IssueRow closedAt(Instant at) {
            this.closedAt = at;
            return this;
        }
    }

    @Entity
    @DynamicUpdate
    @Table(name = "issue_dashboard_order")
    static class OrderRow {

        @Id
        @Column(name = "processing_id")
        private String processingId;
        @Version
        private long version;
        @Column(name = "state")
        private String state;
        @Column(name = "assignee")
        private String assignee;
        @JdbcTypeCode(SqlTypes.JSON)
        @Column(name = "lines")
        private List<OrderLine> lines;

        protected OrderRow() {
        }

        OrderRow(String processingId) {
            this.processingId = processingId;
        }

        String processingId() {
            return processingId;
        }

        String state() {
            return state;
        }

        String assignee() {
            return assignee;
        }

        String lineName(String productNumber) {
            if (lines == null) {
                return null;
            }
            return lines.stream()
                    .filter(line -> line.productNumber().equals(productNumber))
                    .map(OrderLine::name)
                    .findFirst()
                    .orElse(null);
        }

        OrderRow startedWith(Order order) {
            this.lines = List.copyOf(order.lines());
            return this;
        }

        OrderRow assignedTo(String employeeId) {
            this.assignee = employeeId;
            return this;
        }

        OrderRow held() {
            this.state = ProcessingState.ON_HOLD.wireName();
            return this;
        }

        OrderRow resumed(String resumedState) {
            this.state = resumedState;
            return this;
        }
    }
}
