package shop.fulfillment.kernel;

import java.util.List;

public record Address(String street, String city, String postalCode, String country) {

    public Address {
        requirePresent(street, "street");
        requirePresent(city, "city");
        requirePresent(postalCode, "postalCode");
        requirePresent(country, "country");
    }

    private static void requirePresent(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new FulfillmentException(FulfillmentException.Error.ORDER_INCOMPLETE, List.of("address." + name));
        }
    }
}
