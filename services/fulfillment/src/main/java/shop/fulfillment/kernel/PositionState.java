package shop.fulfillment.kernel;

public enum PositionState {
    PENDING,
    PICKED,
    PACKED;

    public String wireName() {
        return switch (this) {
            case PENDING -> "awaitingScan";
            case PICKED -> "picked";
            case PACKED -> "packed";
        };
    }
}
