package shop.shopping.checkout;

import shop.shopping.customer.Contact;
import shop.shopping.customer.CustomerProfile;
import shop.shopping.order.OrderedOrder;

/**
 * Element 13 §Port: the customer record this slice reads the recipient from, writes the contact data to, and reports the placed
 * order to — three operations and no fourth, the names fixed by the board and nothing else about them (D11).
 *
 * <p>Package-private on purpose, the same shape and the same reasoning as {@link PaymentConfirmations} and
 * {@link OfferSnapshotRead}: this slice declares the port and an adapter in this slice implements it, so nothing outside
 * {@code shop.shopping.checkout} may name it and no other context gains a contract it never signed. It is a <em>secondary
 * port</em>, not a contract port — the {@link FixtureCustomerData} behind it is replaced by a CRM client without this interface
 * moving, which is the whole point of the port (D11).
 *
 * <p>The name is the plan's: {@code index.md} capability 13 is {@code CustomerDataRead}, and element 13 §Port fixes this port as
 * {@code CustomerData}. The customer id is a {@code String} and not element 13's {@code CustomerId}, because no shared model
 * package carries such a type and this slice already keys the customer on a string ({@code CheckoutProcess.customerId()},
 * {@code DocumentLastRecipientStore}) — a second spelling of one identifier would be a value nothing changes.
 *
 * <p><strong>The port never holds a veto over a checkout</strong> (D14, element 13 §Why the CRM cannot be on the checkout's
 * critical path). The recipient address and phone are this slice's own, stored with the order-in-progress and reused on the next
 * visit; the CRM read is one optional source that may answer nothing. So every operation has a defined behaviour when the CRM
 * does not answer, and no answer of it can refuse a checkout: the adapter raises
 * {@link shop.shopping.error.ShoppingException.Error#CRM_UNAVAILABLE} — one code for a timeout, an error answer, a rejected
 * credential and a body that does not read — and <strong>every caller swallows it, logs the customer id and keeps going</strong>.
 * The code never reaches the wire.
 *
 * <p>Nothing calls the port yet — this increment ships the port and its fixture (D11) — so the swallowing is the rule element 05
 * RULE-8 and element 11 own, not something this interface can enforce: a caller that lets the refusal out turns a degraded display
 * into a {@code 500}. That is why the one code is documented here and proven on the adapter.
 * *
 * <p>Nothing is retried, queued, cached or timed here: a failed write is simply not repeated, because the next save carries the
 * whole contact block again and a queue would be a second write model (element 13 §Recommendations 2 and 3). The read is not
 * remembered either — the caller decides when to ask, and only on a checkout that holds no recipient yet (element 05 RULE-1,
 * RULE-8).
 */
interface CustomerData {

    /**
     * Reads what the CRM knows about one customer.
     *
     * @param customerId the customer the checkout belongs to
     * @return the profile, every component absent when the CRM did not say — a customer the CRM knows nobody is
     *         {@link CustomerProfile#nobody()}, never {@code null} and never an error
     */
    CustomerProfile getCustomerData(String customerId);

    /**
     * Writes the recipient's contact block, whole (element 13 §Recommendations 2).
     *
     * @param customerId the customer the contact data belongs to
     * @param contact    the three components element 11 §3 collects, and nothing of the invoicing half (D12)
     */
    void updateCustomerData(String customerId, Contact contact);

    /**
     * Reports that an order exists — a notification, never a two-phase commit (element 13 §Failure modes, D11).
     *
     * @param customerId the customer who placed it
     * @param order      what was bought, when, and the one money value that crosses to the CRM (Q18)
     */
    void ordered(String customerId, OrderedOrder order);
}
