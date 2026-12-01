package shop.shopping.delivery;

import java.util.List;
import java.util.Objects;

/**
 * Element 09's whole answer for one content and one choice: the verdicts in the catalogue's configured order, so element 11 §1
 * renders {@code deliveryOptions[]} from this list and the catalogue side by side (D16).
 *
 * <p>The order is part of the decision: one row per offered entry in configured order, plus — only when the choice names a code
 * the catalogue does not offer — that code appended <strong>last</strong>. Never a map's iteration order and never "feasible
 * first": the same request answers the same rows in the same order, run after run (element 09 §Determinism).
 *
 * @param rows the ordered verdicts, never empty when the request offers or requests anything
 */
public record MethodVerdicts(List<MethodVerdict> rows) {

    public MethodVerdicts {
        rows = List.copyOf(Objects.requireNonNull(rows, "rows"));
    }
}
