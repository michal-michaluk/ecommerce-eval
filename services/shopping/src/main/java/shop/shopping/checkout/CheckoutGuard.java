package shop.shopping.checkout;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import shop.shopping.customer.Recipient;
import shop.shopping.delivery.MethodVerdicts;

/**
 * Element 10: the terminal decision of the checkout — one pure function of the state, answering {@code allowed} or a refusal that
 * lists every unmet condition in element 11's own order (D27, SRT 85-91).
 *
 * <p><strong>Five conditions, no short-circuit, one code each.</strong> C1 no delivery is chosen; C2 that delivery is not feasible
 * for this content, applicable only when a delivery <em>is</em> chosen, because with none there is no method to judge and C1 alone
 * answers (G2); C3 the recipient is absent or one of its six components is blank; C4 an invoice is wanted and its company name or
 * tax id is blank; C5 a re-priced line carries no catalogue details or is not for sale. Inside that applicable set every condition
 * is evaluated and every unmet one reported, so the customer fixes the checkout in one attempt rather than five (G12, G13), and the
 * order is C1 → C5 whatever the page renders (G15).
 *
 * <p><strong>C5 is re-derived, never read.</strong> The blocking fact is each line's own {@code productNumber}, {@code name} and
 * {@code state}: a {@code stale} line whose read answered keeps both identifiers and passes (G11, element 08 B-3), while an
 * {@code unavailable} line and a read that left no identifiers refuse (G9, G10, element 08 RULE-3/RULE-4). Element 08's
 * {@code blocked} list states the same fact on the re-pricing side; this decision takes no stored flag's word for it.
 *
 * <p><strong>What it never does.</strong> It does not mutate — no write, no event, no fulfilment call, no basket operation, no clock
 * read, no I/O — so the same state answers the same verdict, code for code (G14, D27). It is not an error path: a refusal raises
 * nothing and carries no status (element 11 renders it as {@code 422 CHECKOUT_NOT_READY}), and it never repairs — no default method,
 * no filled phone, no retried read, no re-priced line (rule 6). It reads no payment confirmation and no total, because both are
 * obtained after this step of the same transaction (D22, G16). A C5 refusal still leaves the checkout {@code open} and mints no
 * {@code placedAt} (D49): the transition is element 03's, and it happens only after an {@code allowed} answer.
 *
 * <p><strong>{@code missing[]} names what is absent, not why.</strong> Element 11 §3's payload paths, nested as the request is, one
 * entry per blank component in that payload's own field order and the whole block when the block itself is absent (D37, D50). C1, C2
 * and C5 name no component — a choice is not a field, and an unread offer is named by element 08's blocked ids — so a refusal on
 * those alone carries {@code []}.
 */
final class CheckoutGuard {

    private static final String RECIPIENT = "recipient";

    private static final String RECIPIENT_NAME = "recipient.name";

    private static final String RECIPIENT_PHONE = "recipient.phone";

    private static final String RECIPIENT_STREET = "recipient.address.street";

    private static final String RECIPIENT_CITY = "recipient.address.city";

    private static final String RECIPIENT_POSTAL_CODE = "recipient.address.postalCode";

    private static final String RECIPIENT_COUNTRY = "recipient.address.country";

    private static final String INVOICE_BUYER_NAME = "invoice.buyerName";

    private static final String INVOICE_NIP = "invoice.nip";

    private CheckoutGuard() {
    }

    /**
     * Decides one checkout state.
     *
     * @param state the lines, the choice, element 09's verdicts, the recipient and its invoice block (element 10 §Interface)
     * @return {@code allowed} when every applicable condition is satisfied, otherwise every unmet condition's code and the absent
     *         components behind C3 and C4
     */
    static GuardVerdict decide(GuardState state) {
        Objects.requireNonNull(state, "state");
        List<String> reasons = new ArrayList<>();
        List<String> missing = new ArrayList<>();
        if (state.delivery() == null) {
            reasons.add(GuardReason.DELIVERY_NOT_CHOSEN);
        }
        if (aChosenMethodIsInfeasible(state)) {
            reasons.add(GuardReason.DELIVERY_METHOD_NOT_FEASIBLE);
        }
        if (recipientIsIncomplete(state.recipient(), missing)) {
            reasons.add(GuardReason.RECIPIENT_MISSING);
        }
        if (invoicingIsIncomplete(state.invoicing(), missing)) {
            reasons.add(GuardReason.INVOICING_DATA_INCOMPLETE);
        }
        if (aLineIsUnorderable(state.lines())) {
            reasons.add(GuardReason.OFFER_DETAILS_MISSING);
        }
        return reasons.isEmpty() ? GuardVerdict.allowedVerdict() : GuardVerdict.refused(reasons, missing);
    }

    /**
     * C2, applicable only to a chosen method: element 09's answer is read for that very code. A list that names no feasible row for
     * it — one computed for another content, which D24's re-validation exists to prevent — is refused rather than assumed good, so a
     * precondition break fails closed.
     */
    private static boolean aChosenMethodIsInfeasible(GuardState state) {
        return state.delivery() != null && !answersFeasible(state.feasibility(), state.delivery().methodCode());
    }

    private static boolean answersFeasible(MethodVerdicts feasibility, String methodCode) {
        return feasibility.rows().stream().anyMatch(row -> row.feasible() && row.methodCode().equals(methodCode));
    }

    /** C3: the whole block when no recipient was saved, otherwise every blank component in element 11 §3's field order (D40). */
    private static boolean recipientIsIncomplete(Recipient recipient, List<String> missing) {
        if (recipient == null) {
            missing.add(RECIPIENT);
            return true;
        }
        List<String> absent = new ArrayList<>();
        addIfBlank(absent, recipient.name(), RECIPIENT_NAME);
        addIfBlank(absent, recipient.phone(), RECIPIENT_PHONE);
        addIfBlank(absent, recipient.address().street(), RECIPIENT_STREET);
        addIfBlank(absent, recipient.address().city(), RECIPIENT_CITY);
        addIfBlank(absent, recipient.address().postalCode(), RECIPIENT_POSTAL_CODE);
        addIfBlank(absent, recipient.address().country(), RECIPIENT_COUNTRY);
        missing.addAll(absent);
        return !absent.isEmpty();
    }

    /** C4: vacuous with the flag off, and with it on both company fields are required — the two paths {@code invoice.*} (D12). */
    private static boolean invoicingIsIncomplete(GuardState.Invoicing invoicing, List<String> missing) {
        if (!invoicing.needed()) {
            return false;
        }
        List<String> absent = new ArrayList<>();
        addIfBlank(absent, invoicing.buyerName(), INVOICE_BUYER_NAME);
        addIfBlank(absent, invoicing.nip(), INVOICE_NIP);
        missing.addAll(absent);
        return !absent.isEmpty();
    }

    /** C5: one line without its details, or one that is not for sale, blocks the order — the catalogue did not answer about it. */
    private static boolean aLineIsUnorderable(List<RepricedLine> lines) {
        return lines.stream().anyMatch(line -> line.state() == RepricedLine.State.unavailable
                || isBlank(line.productNumber())
                || isBlank(line.name()));
    }

    private static void addIfBlank(List<String> absent, String component, String path) {
        if (isBlank(component)) {
            absent.add(path);
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
