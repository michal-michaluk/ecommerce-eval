package shop.shopping.checkout;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import shop.shopping.customer.Recipient;

record SaveRecipient(
        @NotBlank(message = "a recipient states a name") String name,
        @NotBlank(message = "a recipient states a phone") String phone,
        @Valid @NotNull(message = "a recipient states an address") Address address,
        @Valid @NotNull(message = "a recipient states whether an invoice is wanted") Invoice invoice) {

    Recipient asRecipient() {
        return new Recipient(name, phone, address.asAddress(),
                new Recipient.Invoicing(invoice.needed(), invoice.buyerName(), invoice.nip()));
    }

    record Address(
            @NotBlank(message = "an address states a street") String street,
            @NotBlank(message = "an address states a city") String city,
            @NotBlank(message = "an address states a postal code") String postalCode,
            @NotBlank(message = "an address states a country") String country) {

        shop.shopping.customer.Address asAddress() {
            return new shop.shopping.customer.Address(street, city, postalCode, country);
        }
    }

    record Invoice(
            @NotNull(message = "an invoice block states whether an invoice is needed") Boolean needed,
            String buyerName,
            String nip) {
    }
}
