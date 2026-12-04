package shop.shopping.customer;

import java.util.Objects;

public record Contact(String name, String phone, Address address) {

    public Contact {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("a contact states no name");
        }
        if (phone == null || phone.isBlank()) {
            throw new IllegalArgumentException("the contact of " + name + " states no phone");
        }
        Objects.requireNonNull(address, "address");
    }
}
