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

final class FixtureCustomerData implements CustomerData {

    static final String A_KNOWN_CUSTOMER = "C-42";

    static final String A_CUSTOMER_NOBODY_KNOWS = "C-43";

    private static final Map<String, CustomerProfile> SEEDS = Map.of(
            A_KNOWN_CUSTOMER, new CustomerProfile("Celina Klient", "+48504773082",
                    new Address("Żwirki i Wigury 7/9", "Wrocław", "54-621", "PL"), List.of()),
            A_CUSTOMER_NOBODY_KNOWS, CustomerProfile.nobody());

    private final Fault fault;
    private final List<Update> updates = new CopyOnWriteArrayList<>();
    private final List<Report> reports = new CopyOnWriteArrayList<>();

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

    List<Update> updates() {
        return List.copyOf(updates);
    }

    List<Report> reports() {
        return List.copyOf(reports);
    }

    private void ensureTheCrmAnswers(String operation, String customerId) {
        if (fault == Fault.unavailable) {
            throw new ShoppingException(ShoppingException.Error.CRM_UNAVAILABLE, operation, customerId);
        }
    }

    private static String named(String customerId, String operation) {
        if (customerId == null || customerId.isBlank()) {
            throw new IllegalArgumentException("the CRM " + operation + " names no customerId");
        }
        return customerId;
    }

    record Update(String customerId, Contact contact) {
    }

    record Report(String customerId, OrderedOrder order) {
    }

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
