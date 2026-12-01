package shop.shopping.checkout;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

import shop.shopping.customer.Address;
import shop.shopping.customer.Contact;
import shop.shopping.customer.CustomerProfile;
import shop.shopping.error.ShoppingException;
import shop.shopping.order.OrderedOrder;

/**
 * Element 13 §Fixture adapter: the one implementation of {@link CustomerData} this increment has, because no CRM schema exists
 * anywhere — not in the repository, not in the materials (D11).
 *
 * <p><strong>Two customers and one fault switch, not a dataset.</strong> {@code C-42} is Celina Klient with a phone and an address
 * as four components, the shape D40 requires, and no order history; {@code C-43} is the customer the CRM knows nobody — every
 * component absent and the history empty. A customer id nobody seeded answers {@link CustomerProfile#nobody()} exactly as
 * {@code C-43} does, which is the same empty block the unavailable case leaves at the caller: the CRM knowing nobody is not an
 * error (element 05 RULE-8, element 13 §Failure modes).
 *
 * <p>{@code checkout.crm.fault} decides how it answers and has no default in code (D46). {@code none} answers the seeds;
 * {@code unavailable} raises {@link ShoppingException.Error#CRM_UNAVAILABLE} on <strong>all three operations</strong> — one code
 * for every way a CRM fails to answer — and this adapter is where the refusal is <em>stated</em>, never where it is swallowed: the
 * callers keep going, which is what keeps the CRM out of the checkout's critical path (D14). A fault value nobody declared is a
 * configuration defect, refused while the bean is created.
 *
 * <p><strong>Writes are recorded</strong> so a test can prove a save reached the adapter and that a failed one left no trace: the
 * two lists answer what was written, in order, and are read-only views. They are copy-on-write, because the bean is a singleton
 * that a request thread writes while a reader or a test copies it. A write the fault refused is not recorded, because it did not
 * happen. Nothing is retried, queued or timed — there is no clock here at all, since the port takes every instant from its
 * caller (element 13 §Recommendations 3, D14).
 */
final class FixtureCustomerData implements CustomerData {

    /** The customer the CRM knows: Celina Klient, a phone and a four-component address, an empty history. */
    static final String A_KNOWN_CUSTOMER = "C-42";

    /** The customer the CRM knows nobody: every component absent, an empty history — not an error. */
    static final String A_CUSTOMER_NOBODY_KNOWS = "C-43";

    private static final Map<String, CustomerProfile> SEEDS = Map.of(
            A_KNOWN_CUSTOMER, new CustomerProfile("Celina Klient", "+48504773082",
                    new Address("Żwirki i Wigury 7/9", "Wrocław", "54-621", "PL"), List.of()),
            A_CUSTOMER_NOBODY_KNOWS, CustomerProfile.nobody());

    private final Fault fault;
    private final List<Update> updates = new CopyOnWriteArrayList<>();
    private final List<Report> reports = new CopyOnWriteArrayList<>();

    /**
     * The fixture a deployment states.
     *
     * @param fault {@code none} or {@code unavailable} (D46)
     */
    FixtureCustomerData(String fault) {
        this.fault = Fault.of(fault);
    }

    @Override
    public CustomerProfile getCustomerData(String customerId) {
        String customer = named(customerId, "getCustomerData");
        ensureTheCrmAnswers("getCustomerData", customer);
        return SEEDS.getOrDefault(customer, CustomerProfile.nobody());
    }

    @Override
    public void updateCustomerData(String customerId, Contact contact) {
        String customer = named(customerId, "updateCustomerData");
        Objects.requireNonNull(contact, "contact");
        ensureTheCrmAnswers("updateCustomerData", customer);
        updates.add(new Update(customer, contact));
    }

    @Override
    public void ordered(String customerId, OrderedOrder order) {
        String customer = named(customerId, "ordered");
        Objects.requireNonNull(order, "order");
        ensureTheCrmAnswers("ordered", customer);
        reports.add(new Report(customer, order));
    }

    /** Every contact block the CRM accepted, in the order it was written — the observable a save is proven by. */
    List<Update> updates() {
        return List.copyOf(updates);
    }

    /** Every order the CRM accepted, in the order it was reported — the report is a notification, so it is only ever recorded. */
    List<Report> reports() {
        return List.copyOf(reports);
    }

    /**
     * The one refusal every failure of the CRM shares: a timeout, an error answer, a rejected credential, a body that does not
     * read — stated here with the operation and the customer, never reaching the wire (element 13 §Port, D14).
     */
    private void ensureTheCrmAnswers(String operation, String customerId) {
        if (fault == Fault.unavailable) {
            throw new ShoppingException(ShoppingException.Error.CRM_UNAVAILABLE, operation, customerId);
        }
    }

    /** A customer id is a caller's obligation: an operation that names none is a defect, not a CRM outcome. */
    private static String named(String customerId, String operation) {
        if (customerId == null || customerId.isBlank()) {
            throw new IllegalArgumentException("the CRM " + operation + " names no customerId");
        }
        return customerId;
    }

    /**
     * One contact block the adapter accepted.
     *
     * @param customerId the customer it belongs to
     * @param contact    the three components written
     */
    record Update(String customerId, Contact contact) {
    }

    /**
     * One order the adapter accepted.
     *
     * @param customerId the customer who placed it
     * @param order      the four named parts and the one money value reported
     */
    record Report(String customerId, OrderedOrder order) {
    }

    /** The two answers {@code checkout.crm.fault} may state (D46); anything else is a configuration defect. */
    private enum Fault {
        none("none"),
        unavailable("unavailable");

        private final String configured;

        Fault(String configured) {
            this.configured = configured;
        }

        static Fault of(String configured) {
            for (Fault fault : values()) {
                if (fault.configured.equals(configured)) {
                    return fault;
                }
            }
            throw new IllegalArgumentException("checkout.crm states fault " + configured
                    + ", known are none, unavailable");
        }
    }
}
