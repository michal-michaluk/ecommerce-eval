package shop.shopping.customer;

public record Address(String street, String city, String postalCode, String country) {

    public Address {
        ensureStated(street, "street");
        ensureStated(city, "city");
        ensureStated(postalCode, "postalCode");
        ensureStated(country, "country");
    }

    private static void ensureStated(String value, String component) {
        if (value == null) {
            throw new IllegalArgumentException("an address states no " + component);
        }
    }
}
