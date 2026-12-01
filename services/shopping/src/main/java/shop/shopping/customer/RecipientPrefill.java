package shop.shopping.customer;

import java.util.Optional;

/**
 * Element 05 RULE-1 and RULE-8: the block the next visit's form opens with — the checkout's own last-used recipient and, only when
 * that store is empty, what the CRM read still knows. Resolved on the read and <strong>never stored</strong>: the next save is what
 * writes a recipient, so an already-held one is never replaced, merged into or blanked, and the guard keeps judging the held value
 * (element 05 RULE-8, element 10 C3).
 *
 * <p><strong>Two sources, one order.</strong> The {@code LastRecipientStore} answers first, because it is the customer's own last
 * write; the {@code CustomerData} read is asked only when that store holds nothing, and it is best effort — its refusal is swallowed
 * by the caller, which leaves the block empty rather than failing a read (element 13 §Failure modes, D14). The two are never merged:
 * one source answers one prefill.
 *
 * <p><strong>A component the source did not state stays absent.</strong> Both sources speak the one {@link Address}, so nothing is
 * mapped and nothing is converted, and a profile stating nothing at all is {@link Optional#empty()} — "there is nothing to
 * prefill", which the wire answers as {@code "recipient": null}, never as a blank recipient (element 11 §1). It is therefore not
 * {@link Contact}: that is the whole-block CRM write, and a prefill is a form whose components the customer may have left unstated
 * (element 05 RULE-8, D14).
 *
 * <p><strong>Neither source carries an invoice block, and the store's is dropped on purpose.</strong> A stored recipient keeps the
 * {@code invoicing} of the order that wrote it, and this prefill reads only the name, the phone and the address: the flag is the
 * customer's statement about <em>that</em> order and a tax id is never reused, so a prefill shows no invoice and the customer states
 * it again (element 05 RULE-4, Q-05-2).
 *
 * @param name    the consignee, absent when no source stated one
 * @param phone   how the receiver is reached, absent when no source stated one — verbatim, no format check (RULE-3)
 * @param address the one address that serves delivery and invoicing, absent when no source stated one (RULE-6)
 */
public record RecipientPrefill(String name, String phone, Address address) {

    /** The customer's last used recipient: a stored value is complete by construction (element 05 RULE-2), and its invoice half is
     * dropped — see the type's own note. */
    public static RecipientPrefill remembered(Recipient recipient) {
        return new RecipientPrefill(recipient.name(), recipient.phone(), recipient.address());
    }

    /** What element 13's read answered, component by component — {@code empty()} when the CRM stated no component at all. */
    public static Optional<RecipientPrefill> read(CustomerProfile profile) {
        RecipientPrefill prefill = new RecipientPrefill(profile.name(), profile.phone(), profile.address());
        return prefill.statesNothing() ? Optional.empty() : Optional.of(prefill);
    }

    private boolean statesNothing() {
        return name == null && phone == null && address == null;
    }
}
