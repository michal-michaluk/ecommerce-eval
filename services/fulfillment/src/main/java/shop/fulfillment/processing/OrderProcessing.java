package shop.fulfillment.processing;

import lombok.Builder;

import java.util.List;

import shop.fulfillment.kernel.FulfillmentIssue;
import shop.fulfillment.kernel.Order;
import shop.fulfillment.kernel.OrderPosition;
import shop.fulfillment.kernel.OrderProcessingId;
import shop.fulfillment.kernel.ParcelId;
import shop.fulfillment.kernel.ProcessingState;

@Builder
record OrderProcessing(
        OrderProcessingId processingId,
        Order order,
        String orderHash,
        String assignee,
        ProcessingState state,
        ProcessingState heldState,
        List<OrderPosition> positions,
        ParcelId parcelId,
        List<FulfillmentIssue> issues) {
}
