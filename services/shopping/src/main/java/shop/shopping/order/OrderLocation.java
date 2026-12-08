package shop.shopping.order;

import shop.shopping.customer.Address;
import shop.shopping.error.ShoppingException;

public record OrderLocation(Kind kind, String pointId, Address address) {

    public OrderLocation {
        if (kind == null) {
            throw new ShoppingException(ShoppingException.Error.ORDER_INCOMPLETE, "delivery.location.kind");
        }
        switch (kind) {
            case PICKUP_POINT -> ensureThePointIsNamed(pointId, address);
            case ADDRESS -> ensureTheAddressIsNamed(pointId, address);
        }
    }

    private static void ensureThePointIsNamed(String pointId, Address address) {
        if (pointId == null || pointId.isBlank() || address != null) {
            throw new ShoppingException(ShoppingException.Error.ORDER_INCOMPLETE, "delivery.location.pointId");
        }
    }

    private static void ensureTheAddressIsNamed(String pointId, Address address) {
        if (address == null || pointId != null) {
            throw new ShoppingException(ShoppingException.Error.ORDER_INCOMPLETE, "delivery.location.address");
        }
    }

    public enum Kind {
        PICKUP_POINT,
        ADDRESS
    }
}
