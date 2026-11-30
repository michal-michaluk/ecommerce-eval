package shop.shopping.checkout;

/**
 * Element 13 §{@code CustomerProfile} and Q19 (answered by D40): one postal address as the <strong>four components</strong> the
 * CRM holds and fulfilment's {@code Address} requires — {@code street}, {@code postalCode}, {@code city}, {@code country} — and
 * nothing else.
 *
 * <p>The capture's three display lines ({@code Żwirki i Wigury 7/9}, {@code 54-621 Wrocław}, {@code Polska}) are these four
 * rendered, so the derivation is a formatting step performed where the page is built and <strong>never here</strong>: no adapter
 * parses a display string back into components, and no display line is stored beside them (D40).
 *
 * <p>All four are required, because an address that misses a component is not an address the order can be sent to (element 05
 * RULE-2). Nothing is normalised and nothing is checked: no postal-code pattern, no country vocabulary — the value states what
 * was received. A blank component is refused rather than carried, because a CRM answer whose {@code city} is an empty string is a
 * body that did not read, which is {@code CRM_UNAVAILABLE} and never a value the prefill would show.
 *
 * <p><strong>This record is not an alias of {@code RecipientAddress}</strong> and neither is converted into the other by position:
 * the two spell the same four components in the order their own sources cite — element 13's table here, element 05 §Instance A and
 * fulfilment's {@code Address} there — so the prefill that carries a read address into the recipient block maps component by
 * component, by name. That mapping belongs to the caller element 05 RULE-8 defines; until it exists the two records never touch.
 *
 * @param street     the street and number
 * @param postalCode the postal code, verbatim
 * @param city       the city
 * @param country    the ISO-3166 alpha-2 code
 */
record CustomerAddress(String street, String postalCode, String city, String country) {

    CustomerAddress {
        ensureStated(street, "street");
        ensureStated(postalCode, "postalCode");
        ensureStated(city, "city");
        ensureStated(country, "country");
    }

    private static void ensureStated(String value, String component) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("an address states no " + component);
        }
    }
}
