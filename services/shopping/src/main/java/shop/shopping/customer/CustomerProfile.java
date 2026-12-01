package shop.shopping.customer;

import java.util.List;
import java.util.Objects;

/**
 * Element 13 §{@code CustomerProfile}: what the CRM answered about one customer — the name, the phone, the address and the
 * order history, every component optional.
 *
 * <p>Absent means exactly "the CRM did not say" and is never a value to fabricate: a stated component is non-blank, so absence
 * has one spelling and no caller branches on {@code null} versus an empty string. A customer the CRM knows nobody is
 * {@link #nobody()} — an empty profile, which is why the read answers a profile rather than a nullable value (element 13 §Port,
 * element 05 RULE-8: a failing or empty read leaves an editable empty form and never degrades a held recipient).
 *
 * <p>The history carries <strong>no money</strong>: prices stay in checkout, so no second place states what an order was worth
 * (element 13 §{@code CustomerProfile}, basket D5's rule). Nothing in this increment renders it — it is the customer's own data
 * and never a checkout decision. Its order is the CRM's and not this record's: {@code placedAt} is the instant the CRM orders it
 * by, so the list is copied exactly as it arrived and nothing is sorted here.
 *
 * @param name         the customer's name, absent when unknown; pre-fills an empty recipient only (D14)
 * @param phone        the customer's phone, absent when unknown; no format check, no material fixes one
 * @param address      the address as four components, absent when unknown (D40)
 * @param orderHistory one entry per order the CRM remembers, empty when it said nothing
 */
public record CustomerProfile(String name, String phone, Address address, List<OrderHistoryEntry> orderHistory) {

    public CustomerProfile {
        ensureStated(name, "name");
        ensureStated(phone, "phone");
        orderHistory = List.copyOf(Objects.requireNonNull(orderHistory, "orderHistory"));
    }

    /** The empty profile: the CRM answered nobody, or answered nothing at all (element 13 §{@code CustomerProfile}). */
    public static CustomerProfile nobody() {
        return new CustomerProfile(null, null, null, List.of());
    }

    /** A component is stated or absent, never blank — two spellings of "unknown" would make the prefill branch twice. */
    private static void ensureStated(String value, String component) {
        if (value != null && value.isBlank()) {
            throw new IllegalArgumentException("the profile states a blank " + component);
        }
    }
}
