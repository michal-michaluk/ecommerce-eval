package shop.fulfillment.orders;

import java.time.Instant;

import shop.fulfillment.kernel.ProcessingState;

record OrdersListEntry(
        String processingId,
        String state,
        String assignee,
        String recipient,
        String positionProgress,
        Instant placedAt,
        boolean onHold) {

    static OrdersListEntry ofNullable(OrdersListProjection.OrdersListRow row) {
        if (row.state() == null || row.placedAt() == null) {
            return null;
        }
        ProcessingState state = ProcessingState.valueOf(row.state());
        return new OrdersListEntry(row.processingId(), state.wireName(), row.assignee(), row.recipient(),
                progress(row), row.placedAt(), state == ProcessingState.ON_HOLD);
    }

    private static String progress(OrdersListProjection.OrdersListRow row) {
        return row.positionsPacked() + "/" + row.positionsTotal() + " packed";
    }
}
