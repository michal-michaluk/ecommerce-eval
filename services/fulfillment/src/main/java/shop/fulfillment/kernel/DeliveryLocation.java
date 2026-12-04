package shop.fulfillment.kernel;

import java.util.List;

public record DeliveryLocation(LocationKind kind, String pointId, Address address) {

    public DeliveryLocation {
        boolean byPoint = kind == LocationKind.PICKUP_POINT && pointId != null && address == null;
        boolean byAddress = kind == LocationKind.ADDRESS && address != null && pointId == null;
        if (!byPoint && !byAddress) {
            throw new FulfillmentException(
                    FulfillmentException.Error.ORDER_INCOMPLETE, List.of(absentPart(kind)));
        }
    }

    private static String absentPart(LocationKind kind) {
        return kind == LocationKind.PICKUP_POINT
                ? "delivery.location.pointId"
                : "delivery.location.address";
    }
}
