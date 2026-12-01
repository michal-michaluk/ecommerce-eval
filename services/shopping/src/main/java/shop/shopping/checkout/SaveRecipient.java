package shop.shopping.checkout;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import shop.shopping.customer.Recipient;

/**
 * Element 11 §3's command — element 03's {@code SaveRecipient} as the route carries it: the recipient and its invoice block, replaced
 * whole, because no partial edit exists (element 05 §Behaviour, D14).
 *
 * <p>Its annotations state only what makes the body a command at all: a blank name, phone or address component is the transport's
 * {@code 400} and never a stored value (element 05 RULE-2, D40). The invoicing rule is deliberately <em>not</em> an annotation: a wanted
 * document without its buyer name or tax id is {@code 422 INVOICING_DATA_INCOMPLETE} with element 10's markers and payload paths, which
 * is {@link Recipient.Invoicing}'s own refusal and the one the confirm answers too (element 05 RULE-5, element 10 C4, D37).
 *
 * @param name    the consignee, required (element 05)
 * @param phone   how the receiver is reached, required and unchecked for format (element 05 RULE-3, element 10 C3)
 * @param address the four components element 05 splits the display lines into (D40)
 * @param invoice whether a document is wanted and, then, the buyer's name and tax id (D12)
 */
record SaveRecipient(
        @NotBlank(message = "a recipient states a name") String name,
        @NotBlank(message = "a recipient states a phone") String phone,
        @Valid @NotNull(message = "a recipient states an address") Address address,
        @Valid @NotNull(message = "a recipient states whether an invoice is wanted") Invoice invoice) {

    /**
     * The recipient this command replaces the stored one with.
     *
     * @return the recipient as the checkout keeps it, its invoice block refused when a wanted document is incomplete
     */
    Recipient asRecipient() {
        return new Recipient(name, phone, address.asAddress(),
                new Recipient.Invoicing(invoice.needed(), invoice.buyerName(), invoice.nip()));
    }

    /**
     * The address in the four components fulfilment's {@code Address} requires, each one stated (element 05 RULE-2, D40).
     * It is the command's own shape because every component is a required field of the body, and it becomes the one
     * {@link shop.shopping.customer.Address} the checkout keeps.
     *
     * @param street     the street and number
     * @param city       the city
     * @param postalCode the postal code, verbatim — no pattern is checked
     * @param country    the ISO-3166 alpha-2 code
     */
    record Address(
            @NotBlank(message = "an address states a street") String street,
            @NotBlank(message = "an address states a city") String city,
            @NotBlank(message = "an address states a postal code") String postalCode,
            @NotBlank(message = "an address states a country") String country) {

        shop.shopping.customer.Address asAddress() {
            return new shop.shopping.customer.Address(street, city, postalCode, country);
        }
    }

    /**
     * The page's checkbox and the two company fields it reveals — required only while {@code needed} is true, which is element 05
     * RULE-4's rule and the reason neither company field is a {@code @NotBlank} here. With the flag off both are dropped rather than
     * carried (D12).
     *
     * @param needed    the checkbox, required
     * @param buyerName the company the invoice is issued to
     * @param nip       the tax id, carried verbatim — no checksum, no VAT (D12)
     */
    record Invoice(
            @NotNull(message = "an invoice block states whether an invoice is needed") Boolean needed,
            String buyerName,
            String nip) {
    }
}
