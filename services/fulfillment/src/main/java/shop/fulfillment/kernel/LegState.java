package shop.fulfillment.kernel;

public enum LegState {
    PARCEL_REGISTERED,
    PARCEL_READY,
    ASSIGNED_TO_PICKUP,
    PICKED_UP,
    IN_SORTING_FACILITY,
    DELIVERED_TO_CUSTOMER;

    public String wireName() {
        return switch (this) {
            case PARCEL_REGISTERED -> "parcelRegistered";
            case PARCEL_READY -> "parcelReady";
            case ASSIGNED_TO_PICKUP -> "assignedToPickup";
            case PICKED_UP -> "pickedUp";
            case IN_SORTING_FACILITY -> "inSortingFacility";
            case DELIVERED_TO_CUSTOMER -> "deliveredToCustomer";
        };
    }
}
