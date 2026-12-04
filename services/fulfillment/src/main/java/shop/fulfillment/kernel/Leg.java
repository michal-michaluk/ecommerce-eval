package shop.fulfillment.kernel;

public enum Leg {
    L1(LegState.PARCEL_REGISTERED),
    L2(LegState.PARCEL_READY),
    L3(LegState.ASSIGNED_TO_PICKUP),
    L4(LegState.PICKED_UP),
    L5(LegState.IN_SORTING_FACILITY),
    L6(LegState.DELIVERED_TO_CUSTOMER);

    private final LegState legState;

    Leg(LegState legState) {
        this.legState = legState;
    }

    public LegState legState() {
        return legState;
    }
}
