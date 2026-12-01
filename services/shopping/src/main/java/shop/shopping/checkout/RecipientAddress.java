package shop.shopping.checkout;

import java.util.Objects;

/**
 * One postal address in the four components fulfilment's {@code Address} requires — {@code street}, {@code city},
 * {@code postalCode} and {@code country} (D40, element 05 RULE-2).
 *
 * <p>The same value serves delivery and invoicing (element 05 RULE-6): a second address concept is on the deferred list, so a
 * method of kind {@code address} takes this one and the order copies it twice. Nothing is normalised and nothing is parsed —
 * no postal-code pattern, no country vocabulary, no display lines (D12 captures and carries; the three lines of the capture
 * are rendered from these four). A blank component is the transport's required-field rule (element 11 §3's {@code 400} row),
 * never a refusal of this value: the guard names the absent part in its {@code missing[]} and the customer fixes it there.
 *
 * @param street     the street and number, as the customer typed it
 * @param city       the city
 * @param postalCode the postal code, verbatim
 * @param country    the ISO-3166 alpha-2 code (Q-05-1)
 */
record RecipientAddress(String street, String city, String postalCode, String country) {

    RecipientAddress {
        Objects.requireNonNull(street, "street");
        Objects.requireNonNull(city, "city");
        Objects.requireNonNull(postalCode, "postalCode");
        Objects.requireNonNull(country, "country");
    }
}
