package shop.shopping.delivery;

import java.util.List;
import java.util.Objects;

public record MethodVerdict(String methodCode, boolean feasible, String reason) {

    public static final String METHOD_UNKNOWN = "METHOD_UNKNOWN";

    public static final String CONTENT_NOT_ELIGIBLE = "CONTENT_NOT_ELIGIBLE";

    public static final String LOCATION_REQUIRED = "LOCATION_REQUIRED";

    private static final List<String> REASONS =
            List.of(METHOD_UNKNOWN, CONTENT_NOT_ELIGIBLE, LOCATION_REQUIRED);

    public MethodVerdict {
        Objects.requireNonNull(methodCode, "methodCode");
        if (feasible != (reason == null)) {
            throw new IllegalArgumentException("the verdict of " + methodCode + " states feasible " + feasible
                    + " with reason " + reason + ": a feasible row carries no reason and an excluded row carries one");
        }
        if (reason != null && !REASONS.contains(reason)) {
            throw new IllegalArgumentException("the verdict of " + methodCode + " states reason " + reason
                    + ", this decision answers " + REASONS);
        }
    }

    public static MethodVerdict feasible(String methodCode) {
        return new MethodVerdict(methodCode, true, null);
    }

    public static MethodVerdict excluded(String methodCode, String reason) {
        return new MethodVerdict(methodCode, false, reason);
    }
}
