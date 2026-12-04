package shop.shopping.checkout;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import shop.shopping.customer.Recipient;
import shop.shopping.delivery.MethodVerdicts;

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

    private static boolean aChosenMethodIsInfeasible(GuardState state) {
        return state.delivery() != null && !answersFeasible(state.feasibility(), state.delivery().methodCode());
    }

    private static boolean answersFeasible(MethodVerdicts feasibility, String methodCode) {
        return feasibility.rows().stream().anyMatch(row -> row.feasible() && row.methodCode().equals(methodCode));
    }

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
