package shop.shopping.checkout;

import java.util.List;
import java.util.Objects;

import shop.shopping.money.Totals;

record Repricing(
        List<RepricedLine> lines,
        Totals repricedTotals,
        Difference difference,
        List<String> blocked) {

    Repricing {
        lines = List.copyOf(Objects.requireNonNull(lines, "lines"));
        Objects.requireNonNull(repricedTotals, "repricedTotals");
        Objects.requireNonNull(difference, "difference");
        blocked = List.copyOf(Objects.requireNonNull(blocked, "blocked"));
    }
}
