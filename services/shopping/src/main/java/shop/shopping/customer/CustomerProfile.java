package shop.shopping.customer;

import java.util.List;
import java.util.Objects;

public record CustomerProfile(String name, String phone, Address address, List<OrderHistoryEntry> orderHistory) {

    public CustomerProfile {
        ensureStated(name, "name");
        ensureStated(phone, "phone");
        orderHistory = List.copyOf(Objects.requireNonNull(orderHistory, "orderHistory"));
    }

    public static CustomerProfile nobody() {
        return new CustomerProfile(null, null, null, List.of());
    }

    private static void ensureStated(String value, String component) {
        if (value != null && value.isBlank()) {
            throw new IllegalArgumentException("the profile states a blank " + component);
        }
    }
}
