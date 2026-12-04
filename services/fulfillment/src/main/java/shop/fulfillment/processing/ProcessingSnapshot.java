package shop.fulfillment.processing;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import shop.fulfillment.kernel.FulfillmentIssue;
import shop.fulfillment.kernel.OrderPosition;
import shop.fulfillment.kernel.ParcelState;

@JsonInclude(JsonInclude.Include.ALWAYS)
@Builder
record ProcessingSnapshot(
        String processingId,
        String state,
        String assignee,
        List<Position> positions,
        Parcel parcel,
        Issue issue,
        int openIssues,
        @JsonInclude(JsonInclude.Include.NON_NULL) String issueId,
        @JsonInclude(JsonInclude.Include.NON_NULL) String orderState,
        @JsonInclude(JsonInclude.Include.NON_NULL) List<String> closedIssueIds) {

    ProcessingSnapshot {
        positions = List.copyOf(positions);
    }

    record Position(String productNumber, int quantity, String state) {

        static Position of(OrderPosition position) {
            return new Position(position.productNumber(), position.quantity(), position.state().wireName());
        }
    }

    record Parcel(String reference, String waybill, String legState) {

        static Parcel of(ParcelState parcel) {
            return new Parcel(parcel.reference().value(), parcel.carrierIdentity().value(),
                    parcel.legState().wireName());
        }
    }

    @Builder
    record Issue(String issueId, String kind, String productNumber, String reportedBy, Instant reportedAt,
                 Instant closedAt) {

        static Issue of(FulfillmentIssue issue) {
            return new Issue(issue.issueId().value(), issue.kind(), issue.productNumber(), issue.reportedBy(),
                    issue.reportedAt(), issue.closedAt());
        }
    }

    static ProcessingSnapshot of(OrderProcessing processing, Optional<ParcelState> parcel) {
        return new ProcessingSnapshot(processing.processingId().value(), processing.state().wireName(),
                processing.assignee(), processing.positions().stream().map(Position::of).toList(),
                parcel.map(Parcel::of).orElse(null), openIssueOf(processing), openIssuesOf(processing), null, null,
                null);
    }

    ProcessingSnapshot withIssueId(String reportedIssueId) {
        return new ProcessingSnapshot(processingId, state, assignee, positions, parcel, issue, openIssues,
                reportedIssueId, state, closedIssueIds);
    }

    ProcessingSnapshot withClosedIssueIds(List<String> closed) {
        return new ProcessingSnapshot(processingId, state, assignee, positions, parcel, issue, openIssues, issueId,
                orderState, List.copyOf(closed));
    }

    private static Issue openIssueOf(OrderProcessing processing) {
        return processing.issues().stream()
                .filter(FulfillmentIssue::isOpen)
                .map(Issue::of)
                .findFirst()
                .orElse(null);
    }

    private static int openIssuesOf(OrderProcessing processing) {
        return (int) processing.issues().stream()
                .filter(FulfillmentIssue::isOpen)
                .count();
    }
}
