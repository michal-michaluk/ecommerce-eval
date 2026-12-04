package shop.shopping.delivery;

import java.util.List;
import java.util.Objects;

public record MethodVerdicts(List<MethodVerdict> rows) {

    public MethodVerdicts {
        rows = List.copyOf(Objects.requireNonNull(rows, "rows"));
    }
}
