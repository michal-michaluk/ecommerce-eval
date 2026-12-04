package shop.shopping.delivery;

import java.util.Objects;

import shop.shopping.customer.Address;
import shop.shopping.money.Money;
import shop.shopping.error.ShoppingException;

public record DeliveryChoice(String methodCode, Money price, Location location) {

    public DeliveryChoice {
        Objects.requireNonNull(methodCode, "methodCode");
        Objects.requireNonNull(price, "price");
        if (!namesOneDestination(location)) {
            throw new ShoppingException(ShoppingException.Error.DELIVERY_LOCATION_MISSING, methodCode);
        }
    }

    public boolean goesToAPoint() {
        return location.pointId() != null;
    }

    private static boolean namesOneDestination(Location location) {
        return location != null && (location.pointId() == null ^ location.address() == null);
    }

    public record Location(String pointId, Address address) {
    }
}
