package shop.shopping.customer;

import java.util.Objects;

/**
 * Element 13 §{@code Contact}: what {@code CustomerData#updateCustomerData} writes — the recipient's name, phone and address, all
 * three required, and <strong>nothing else</strong>.
 *
 * <p>The invoicing flag, {@code buyerName} and {@code nip} are deliberately absent (D12): they are captured and carried to the
 * order only, and a NIP written to a customer record would be a company fact the customer never agreed to store (element 13
 * §{@code Contact}). The write is the whole block, because a partial update would need a merge rule nobody specified and the page
 * always submits the block (element 13 §Recommendations 2).
 *
 * @param name    the recipient's name, non-blank
 * @param phone   the recipient's phone, non-blank and unchecked for format
 * @param address the recipient's address as four components (D40)
 */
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
