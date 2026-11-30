package shop.shopping.checkout;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Element 10's answer: {@code allowed} and carrying nothing, or {@code refused} with the ordered codes and the payload paths of the
 * absent components (element 10 §Interface, D27, D37).
 *
 * <p><strong>A refusal is not an error and not a sentence.</strong> It raises nothing, knows no status and holds no {@code Money}:
 * the codes are element 11's five in its own order, one per condition and never duplicated, and {@code missing[]} names the fields
 * behind C3 and C4 as element 11 §3's paths, nested as the request is — {@code recipient}, {@code recipient.phone},
 * {@code recipient.address.postalCode}, {@code invoice.buyerName}, {@code invoice.nip} — the whole block when the block itself is
 * absent and one entry per blank component, in the payload's own field order, otherwise (D37, D50). It is <em>always</em> present
 * and is {@code []} when only C1, C2 or C5 refused, because those three name no field: the delivery is a choice and an unread offer
 * is named by element 08's blocked ids (element 10 §Reason codes).
 *
 * <p><strong>Two shapes, never mixed.</strong> {@code allowed} carries no reason and no missing path, a refusal carries at least one
 * code — no "allowed but", no warning channel, no total — and this record refuses to be built otherwise (element 10 §Not
 * conditions, rule 1). It also refuses the lists the wire could not carry: a code outside element 11's five, a duplicate, a code out
 * of C1 → C5 order, and a {@code missing[]} that names components for a condition which names none or names none for C3/C4. The
 * <em>spelling</em> of a path stays {@link CheckoutGuard}'s, since it is the one place a component is read.
 *
 * @param allowed whether every applicable condition was satisfied — the {@code ready} element 11 §1 renders
 * @param reasons the refusal codes in C1 → C5 order, empty when allowed, each at most once
 * @param missing the payload paths of the absent components, empty when allowed or when only C1/C2/C5 refused (D37)
 */
record GuardVerdict(boolean allowed, List<String> reasons, List<String> missing) {

    GuardVerdict {
        reasons = List.copyOf(Objects.requireNonNull(reasons, "reasons"));
        missing = List.copyOf(Objects.requireNonNull(missing, "missing"));
        boolean allowedCarriesNothing = allowed && reasons.isEmpty() && missing.isEmpty();
        boolean refusedNamesACondition = !allowed && !reasons.isEmpty();
        if (!allowedCarriesNothing && !refusedNamesACondition) {
            throw new IllegalArgumentException("a verdict is either allowed with no reason and no missing component, or refused "
                    + "with at least one reason: allowed " + allowed + ", reasons " + reasons + ", missing " + missing);
        }
        ensureTheCodesAreElementElevensInTheirOrder(reasons);
        ensureTheComponentsAreNamedWithTheirCondition(reasons, missing);
    }

    /** The allowed verdict — the whole answer of a state every applicable condition accepted (G1, G3, G8, G11, G14, G16). */
    static GuardVerdict allowedVerdict() {
        return new GuardVerdict(true, List.of(), List.of());
    }

    /**
     * A refusal naming every unmet condition, in element 11's order.
     *
     * @param reasons the codes, one per unmet condition, in C1 → C5 order (G12, G13, G15)
     * @param missing the payload paths behind C3 and C4, in element 11 §3's field order (D37, D50)
     * @return the refused verdict the caller renders and serialises unchanged
     */
    static GuardVerdict refused(List<String> reasons, List<String> missing) {
        return new GuardVerdict(false, reasons, missing);
    }

    /** Element 11 fixes the order, and a record that answered it out of order would serialise a list a client never sees twice. */
    private static void ensureTheCodesAreElementElevensInTheirOrder(List<String> reasons) {
        List<String> inWireOrder = reasons.stream().sorted(Comparator.comparingInt(GuardReason.ALL::indexOf)).toList();
        boolean anOrderedSubset = GuardReason.ALL.containsAll(reasons)
                && reasons.stream().distinct().count() == reasons.size()
                && inWireOrder.equals(reasons);
        if (!anOrderedSubset) {
            throw new IllegalArgumentException("a refusal lists a subset of element 11's codes in that order, each once: "
                    + reasons);
        }
    }

    /** C3 and C4 are the only conditions a component list describes, and each names at least one (element 10 §Reason codes, D37). */
    private static void ensureTheComponentsAreNamedWithTheirCondition(List<String> reasons, List<String> missing) {
        boolean aConditionNamesAComponent = reasons.contains(GuardReason.RECIPIENT_MISSING)
                || reasons.contains(GuardReason.INVOICING_DATA_INCOMPLETE);
        if (aConditionNamesAComponent != !missing.isEmpty()) {
            throw new IllegalArgumentException("missing[] names the components behind C3 and C4 and nothing else: reasons "
                    + reasons + ", missing " + missing);
        }
    }
}
