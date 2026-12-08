package shop.fulfillment.processing;

import lombok.AllArgsConstructor;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

import shop.fulfillment.kernel.DomainEvent;
import shop.fulfillment.kernel.FulfillmentException;
import shop.fulfillment.kernel.FulfillmentIssue;
import shop.fulfillment.kernel.IssueId;
import shop.fulfillment.kernel.Leg;
import shop.fulfillment.kernel.Order;
import shop.fulfillment.kernel.OrderPosition;
import shop.fulfillment.kernel.OrderProcessingId;
import shop.fulfillment.kernel.ParcelId;
import shop.fulfillment.kernel.PositionState;
import shop.fulfillment.kernel.ProcessingState;

@AllArgsConstructor
class OrderFulfillmentProcess {

    final OrderProcessingId processingId;

    final List<DomainEvent> events;

    private final Order order;
    private String assignee;
    private ProcessingState state;
    private List<OrderPosition> positions;
    private ParcelId parcelId;
    private ProcessingState heldState;
    private final List<FulfillmentIssue> issues;

    static OrderFulfillmentProcess startProcessing(OrderProcessingId processingId, Order order) {
        Objects.requireNonNull(order, "order");
        OrderFulfillmentProcess processing = new OrderFulfillmentProcess(processingId, new ArrayList<>(), order,
                null, ProcessingState.PENDING, positionsOf(order), null, null, new ArrayList<>());
        processing.events.add(new DomainEvent.OrderProcessingStarted(processingId, order));
        return processing;
    }

    void assignTo(String employeeId) {
        AssignmentGuard.Verdict verdict = AssignmentGuard.decide(state, assignee, employeeId);
        ensureClaimIsAccepted(verdict);
        if (verdict instanceof AssignmentGuard.Verdict.Grant) {
            assignee = employeeId;
            state = ProcessingState.ASSIGNED;
            events.add(new DomainEvent.EmployeeAssigned(processingId, employeeId));
        }
    }

    void pick(String productNumber, String employeeId) {
        ensureWorkIsInHand("picking", employeeId);
        OrderPosition position = positionOf(productNumber);
        if (position.state() == PositionState.PENDING) {
            positions.set(positions.indexOf(position), position.picked());
            state = state.afterPicking();
            events.add(new DomainEvent.PositionPicked(processingId, productNumber));
        }
    }

    void pack(String productNumber, String employeeId) {
        ensureWorkIsInHand("packing", employeeId);
        OrderPosition position = positionOf(productNumber);
        ensurePackable(position);
        if (position.state() == PositionState.PICKED) {
            positions.set(positions.indexOf(position), position.packed());
            state = state.afterPacking(positionsAllPacked());
            events.add(new DomainEvent.PositionPacked(processingId, productNumber));
        }
    }

    ReadyForDeliveryDecision.Verdict markReady(ParcelId parcelId) {
        boolean parcelRegistered = parcelId != null;
        ReadyForDeliveryDecision.Verdict verdict =
                ReadyForDeliveryDecision.decide(state, positionsAllPacked(), parcelRegistered);
        ensureReadinessIsGranted(verdict);
        if (verdict instanceof ReadyForDeliveryDecision.Verdict.Grant) {
            this.parcelId = parcelId;
            state = ProcessingState.READY_FOR_DELIVERY;
            events.add(new DomainEvent.ReadyForDeliveryConfirmed(processingId, parcelId));
        }
        return verdict;
    }

    void reportIssue(FulfillmentIssue issue) {
        Objects.requireNonNull(issue, "issue");
        HoldDecision.Verdict verdict =
                HoldDecision.decide(HoldDecision.Command.REPORT_ISSUE, state, openIssues().size());
        ensureIssueIsAccepted(verdict);
        ensureIssueIsReportedHere(issue);
        issues.add(issue);
        events.add(new DomainEvent.IssueReported(issue.issueId(), processingId, issue.kind(), issue.productNumber(),
                issue.reportedBy(), issue.reportedAt()));
        placeHoldWhenGranted(verdict, issue.reportedAt());
    }

    void resume(List<IssueId> closedIssueIds, Instant at) {
        Objects.requireNonNull(closedIssueIds, "closedIssueIds");
        ensureIssuesAreKnown(closedIssueIds);
        List<IssueId> remaining = openIssuesAfter(closedIssueIds);
        HoldDecision.Verdict verdict = HoldDecision.decide(HoldDecision.Command.RESUME_HOLD, state, remaining.size());
        ensureHoldIsLiftable(verdict, remaining);
        resumeWhenGranted(verdict, closedIssueIds, at);
    }

    void applyDeliveryState(Leg leg) {
        Objects.requireNonNull(leg, "leg");
        if (leg == Leg.L6 && state == ProcessingState.READY_FOR_DELIVERY) {
            state = ProcessingState.DELIVERED;
            events.add(new DomainEvent.OrderDelivered(processingId));
        }
    }

    OrderProcessing toSnapshot() {
        return new OrderProcessing(processingId, order, order.orderHash(), assignee, state, heldState,
                List.copyOf(positions), parcelId, List.copyOf(issues));
    }

    private static List<OrderPosition> positionsOf(Order order) {
        return order.lines().stream()
                .map(line -> new OrderPosition(line.productNumber(), line.name(), line.quantity(), PositionState.PENDING))
                .collect(Collectors.toCollection(ArrayList::new));
    }

    private void ensureWorkIsInHand(String action, String employeeId) {
        if (state == ProcessingState.PENDING) {
            throw new FulfillmentException(FulfillmentException.Error.WORK_NOT_STARTED, processingId, action);
        }
        if (state == ProcessingState.ON_HOLD) {
            throw new FulfillmentException(FulfillmentException.Error.WORK_IS_ON_HOLD, processingId, action);
        }
        if (!Objects.equals(assignee, employeeId)) {
            throw new FulfillmentException(
                    FulfillmentException.Error.ACTOR_NOT_ALLOWED, employeeId, processingId, action);
        }
    }

    private void ensureClaimIsAccepted(AssignmentGuard.Verdict verdict) {
        if (verdict instanceof AssignmentGuard.Verdict.Refuse refuse) {
            throw new FulfillmentException(
                    FulfillmentException.Error.ASSIGNMENT_REFUSED, processingId, refuse.reason());
        }
    }

    private void ensureReadinessIsGranted(ReadyForDeliveryDecision.Verdict verdict) {
        if (verdict instanceof ReadyForDeliveryDecision.Verdict.Refuse refuse) {
            throw new FulfillmentException(FulfillmentException.Error.READINESS_REFUSED,
                    processingId, List.of(refuse.reason().wireName()));
        }
    }

    private void ensureIssueIsAccepted(HoldDecision.Verdict verdict) {
        if (verdict instanceof HoldDecision.Verdict.Refuse refuse) {
            throw new FulfillmentException(FulfillmentException.Error.HOLD_REFUSED, processingId, refuse.reason());
        }
    }

    private void ensureHoldIsLiftable(HoldDecision.Verdict verdict, List<IssueId> remaining) {
        if (verdict instanceof HoldDecision.Verdict.Refuse) {
            throw new FulfillmentException(FulfillmentException.Error.ISSUES_REMAIN, processingId, remaining,
                    remaining.size());
        }
    }

    private void ensurePackable(OrderPosition position) {
        if (position.state() == PositionState.PENDING) {
            throw new FulfillmentException(FulfillmentException.Error.POSITION_NOT_PICKED,
                    position.productNumber(), position.state());
        }
    }

    private void ensureIssueIsReportedHere(FulfillmentIssue issue) {
        if (!processingId.equals(issue.processingId())) {
            throw new FulfillmentException(FulfillmentException.Error.ISSUE_UNKNOWN, issue.issueId(), processingId);
        }
        if (!Objects.equals(assignee, issue.reportedBy())) {
            throw new FulfillmentException(
                    FulfillmentException.Error.ISSUE_NOT_REPORTED_BY_ASSIGNEE, issue.reportedBy(), processingId);
        }
    }

    private void ensureIssuesAreKnown(List<IssueId> closedIssueIds) {
        for (IssueId issueId : closedIssueIds) {
            boolean known = issues.stream().anyMatch(issue -> issue.issueId().equals(issueId));
            if (!known) {
                throw new FulfillmentException(FulfillmentException.Error.ISSUE_UNKNOWN, issueId, processingId);
            }
        }
    }

    private void placeHoldWhenGranted(HoldDecision.Verdict verdict, Instant since) {
        if (verdict instanceof HoldDecision.Verdict.Grant) {
            heldState = state;
            state = ProcessingState.ON_HOLD;
            events.add(new DomainEvent.HoldPlaced(processingId, since));
        }
    }

    private void resumeWhenGranted(HoldDecision.Verdict verdict, List<IssueId> closedIssueIds, Instant at) {
        if (verdict instanceof HoldDecision.Verdict.Grant) {
            issues.replaceAll(issue -> closedIssueIds.contains(issue.issueId()) ? issue.close(at) : issue);
            state = heldState;
            heldState = null;
            events.add(new DomainEvent.OrderResumed(processingId, state));
        }
    }

    private OrderPosition positionOf(String productNumber) {
        return positions.stream()
                .filter(position -> position.productNumber().equals(productNumber))
                .findFirst()
                .orElseThrow(() -> new FulfillmentException(
                        FulfillmentException.Error.POSITION_UNKNOWN, processingId, productNumber));
    }

    private boolean positionsAllPacked() {
        return positions.stream().allMatch(position -> position.state() == PositionState.PACKED);
    }

    private List<IssueId> openIssues() {
        return openIssuesAfter(List.of());
    }

    private List<IssueId> openIssuesAfter(List<IssueId> closedIssueIds) {
        return issues.stream()
                .filter(issue -> issue.isOpen() && !closedIssueIds.contains(issue.issueId()))
                .map(FulfillmentIssue::issueId)
                .toList();
    }
}
