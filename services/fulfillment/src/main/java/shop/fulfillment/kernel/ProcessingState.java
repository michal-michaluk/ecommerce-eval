package shop.fulfillment.kernel;

public enum ProcessingState {
    PENDING,
    ASSIGNED,
    PICKING,
    PACKED,
    READY_FOR_DELIVERY,
    ON_HOLD,
    DELIVERED;

    public ProcessingState afterPicking() {
        return this == ASSIGNED ? PICKING : this;
    }

    public ProcessingState afterPacking(boolean allPositionsPacked) {
        return allPositionsPacked ? PACKED : this;
    }

    public String wireName() {
        return switch (this) {
            case PENDING -> "pending";
            case ASSIGNED -> "assigned";
            case PICKING -> "picking";
            case PACKED -> "packed";
            case READY_FOR_DELIVERY -> "readyForDelivery";
            case ON_HOLD -> "onHold";
            case DELIVERED -> "delivered";
        };
    }
}
