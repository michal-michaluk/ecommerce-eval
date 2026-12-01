package shop.shopping.customer;

/**
 * One postal address in the four components fulfilment's {@code Address} requires — {@code street}, {@code city},
 * {@code postalCode} and {@code country} (D40, element 05 RULE-2).
 *
 * <p>It lives in {@code customer/} because it is the one address of this context: the same value serves delivery and invoicing
 * (element 05 RULE-6), the recipient and its prefill (element 05 RULE-1), the CRM's own contact block (element 13 §{@code CustomerProfile}, Q19) and the two addresses of the order (element 06 RULE-7, RULE-9), so no caller converts one
 * spelling into another. Nothing is normalised and nothing is parsed — no postal-code pattern, no country vocabulary, no display
 * lines (D12 captures and carries; the three lines of the capture are rendered from these four).
 *
 * <p>A component the customer did not state is absent, never a blank: the transport's required-field rule is element 11 §3's
 * {@code 400} row and the guard names the absent part in its {@code missing[]} (element 10 C3), so a blank one is a state this
 * value carries and never a state it refuses. An absent component is a programming error and is refused here, because a
 * deserialised document states its four components.
 *
 * @param street     the street and number, as the customer typed it
 * @param city       the city
 * @param postalCode the postal code, verbatim
 * @param country    the ISO-3166 alpha-2 code (Q-05-1)
 */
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
