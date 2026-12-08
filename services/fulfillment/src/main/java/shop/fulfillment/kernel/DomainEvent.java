package shop.fulfillment.kernel;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import lombok.Builder;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

import java.time.Instant;

@JsonTypeInfo(use = JsonTypeInfo.Id.NAME)
@JsonSubTypes({
        @JsonSubTypes.Type(value = DomainEvent.OrderProcessingStarted.class, name = "OrderProcessingStarted_v1"),
        @JsonSubTypes.Type(value = DomainEvent.EmployeeAssigned.class, name = "EmployeeAssigned_v1"),
        @JsonSubTypes.Type(value = DomainEvent.PositionPicked.class, name = "PositionPicked_v1"),
        @JsonSubTypes.Type(value = DomainEvent.PositionPacked.class, name = "PositionPacked_v1"),
        @JsonSubTypes.Type(value = DomainEvent.ReadyForDeliveryConfirmed.class,
                name = "ReadyForDeliveryConfirmed_v1"),
        @JsonSubTypes.Type(value = DomainEvent.OrderDelivered.class, name = "OrderDelivered_v1"),
        @JsonSubTypes.Type(value = DomainEvent.IssueReported.class, name = "IssueReported_v1"),
        @JsonSubTypes.Type(value = DomainEvent.HoldPlaced.class, name = "HoldPlaced_v1"),
        @JsonSubTypes.Type(value = DomainEvent.OrderResumed.class, name = "OrderResumed_v1"),
        @JsonSubTypes.Type(value = DomainEvent.StockChanged.class, name = "StockChanged_v1"),
        @JsonSubTypes.Type(value = DomainEvent.DeliveryNumberGenerated.class,
                name = "DeliveryNumberGenerated_v1"),
        @JsonSubTypes.Type(value = DomainEvent.CollectionRequested.class, name = "CollectionRequested_v1"),
        @JsonSubTypes.Type(value = DomainEvent.DeliveryStateNotified.class, name = "DeliveryStateNotified_v1"),
        @JsonSubTypes.Type(value = DomainEvent.DeliveryStatusUnrecognised.class,
                name = "DeliveryStatusUnrecognised_v1")
})
public sealed interface DomainEvent {

    record OrderProcessingStarted(OrderProcessingId processingId, Order order) implements DomainEvent {
    }

    record EmployeeAssigned(OrderProcessingId processingId, String assignee) implements DomainEvent {
    }

    record PositionPicked(OrderProcessingId processingId, String productNumber) implements DomainEvent {
    }

    record PositionPacked(OrderProcessingId processingId, String productNumber) implements DomainEvent {
    }

    record ReadyForDeliveryConfirmed(OrderProcessingId processingId, ParcelId parcelId) implements DomainEvent {
    }

    record OrderDelivered(OrderProcessingId processingId) implements DomainEvent {
    }

    @Builder
    record StockChanged(ProductId productId, LocationCode location, int available, int reserved, Instant observedAt)
            implements DomainEvent {
    }

    record IssueReported(IssueId issueId, OrderProcessingId processingId, String kind, String productNumber,
                         String reportedBy, Instant reportedAt) implements DomainEvent {
    }

    record HoldPlaced(OrderProcessingId processingId, Instant since) implements DomainEvent {
    }

    record OrderResumed(OrderProcessingId processingId, ProcessingState state) implements DomainEvent {
    }

    record DeliveryNumberGenerated(ParcelId parcelId, CarrierIdentity carrierIdentity) implements DomainEvent {
    }

    record CollectionRequested(ParcelId parcelId, CollectionHandle collectionHandle) implements DomainEvent {
    }

    record DeliveryStateNotified(ParcelId parcelId, Leg leg, String carrierStatus) implements DomainEvent {
    }
    record DeliveryStatusUnrecognised(ParcelId parcelId, String carrierStatus, String rawPayload)
            implements DomainEvent {
    }
}
