package shop.shopping.delivery;

import java.util.List;
import java.util.Objects;

/**
 * One row of element 09's answer: the method, whether it can carry this content to this destination, and — when it cannot — the
 * one reason code element 11 §1 renders on the row and element 01 VIEW-7 states in words.
 *
 * <p>{@code reason} is a plain string beside {@code feasible}, never an object and never a second list, and the two members are
 * one fact: a feasible row carries no reason and an excluded row carries exactly one of the three codes below — the record
 * refuses every other combination, including a reason no rule of this decision produces (element 09 §Reason codes).
 *
 * <p>The codes are the wire's spelling (element 11 §2 adopts them verbatim, so no client maps two vocabularies):
 * {@code CONTENT_NOT_ELIGIBLE} is the one an option row can carry, because M2 and M3 are the only rules that exclude an offered
 * entry; {@code METHOD_UNKNOWN} and {@code LOCATION_REQUIRED} answer the choice itself.
 *
 * @param methodCode the catalogue's opaque code, or the requested code M1 appends last (RULE-1)
 * @param feasible   whether the method can carry this content to this destination
 * @param reason     {@code CONTENT_NOT_ELIGIBLE}, {@code METHOD_UNKNOWN} or {@code LOCATION_REQUIRED}, {@code null} when feasible
 */
public record MethodVerdict(String methodCode, boolean feasible, String reason) {

    /** The requested code is not offered — absent, retired, or configured switched off (M1, RULE-7). */
    public static final String METHOD_UNKNOWN = "METHOD_UNKNOWN";

    /** The method cannot carry this content — the configured exclusion (M2) or an unmet declared fact (M3, Q10). */
    public static final String CONTENT_NOT_ELIGIBLE = "CONTENT_NOT_ELIGIBLE";

    /** The chosen method's destination is missing, of the wrong kind, or a point without its point id (M4, RULE-3). */
    public static final String LOCATION_REQUIRED = "LOCATION_REQUIRED";

    /** The three codes this decision answers with, in the order element 09 states them (M1, M2/M3, M4). */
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

    /**
     * The default answer, M5: nothing excluded this method for that content and that destination.
     *
     * @param methodCode the offered method's opaque code (RULE-1)
     * @return the row with no reason
     */
    public static MethodVerdict feasible(String methodCode) {
        return new MethodVerdict(methodCode, true, null);
    }

    /**
     * A refusal, M1–M4: the row keeps its place in the answer and states why the customer cannot choose it.
     *
     * @param methodCode the offered method's code, or the requested code the catalogue does not offer (RULE-1)
     * @param reason     one of this record's three codes
     * @return the excluded row
     */
    public static MethodVerdict excluded(String methodCode, String reason) {
        return new MethodVerdict(methodCode, false, reason);
    }
}
