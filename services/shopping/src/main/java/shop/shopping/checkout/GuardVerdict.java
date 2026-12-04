package shop.shopping.checkout;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;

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

    static GuardVerdict allowedVerdict() {
        return new GuardVerdict(true, List.of(), List.of());
    }

    static GuardVerdict refused(List<String> reasons, List<String> missing) {
        return new GuardVerdict(false, reasons, missing);
    }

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

    private static void ensureTheComponentsAreNamedWithTheirCondition(List<String> reasons, List<String> missing) {
        boolean aConditionNamesAComponent = reasons.contains(GuardReason.RECIPIENT_MISSING)
                || reasons.contains(GuardReason.INVOICING_DATA_INCOMPLETE);
        if (aConditionNamesAComponent != !missing.isEmpty()) {
            throw new IllegalArgumentException("missing[] names the components behind C3 and C4 and nothing else: reasons "
                    + reasons + ", missing " + missing);
        }
    }
}
