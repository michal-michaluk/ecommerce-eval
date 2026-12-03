package shop.shopping.delivery;

/**
 * The three faults a delivery-time configuration can carry, and the whole of what a broken one may be refused with — element 08
 * RULE-1…5, exercised as {@code a broken configuration is refused, not silently repaired} in element 07.
 *
 * <p>Each constant's name <em>is</em> the code the prove document states in its {@code error} column —
 * {@code DUPLICATE_LANE}, {@code ROW_WITHOUT_SOURCE}, {@code MIXED_VERSIONS} — so the vocabulary is closed and a client, a log or
 * a test names the same three words. Nothing repairs a fault: a configuration is either whole or refused, because a repaired one
 * would answer a date from numbers nobody configured (element 07's last family, D15).
 *
 * <p>It lives in {@code delivery/} beside the configuration it refuses, and it raises {@link IllegalArgumentException} rather
 * than a dedicated type: this service has one exception per context ({@code error.single-per-context},
 * {@link shop.shopping.error.ShoppingException}) and its error enum carries the refusals of a client's request, while a
 * configuration document is neither a request nor a programming error — it is the provider's answer that cannot be trusted, and
 * the refusal is the message the fault itself owns. A caller that must act on a specific fault reads the message the fault wrote,
 * and the message begins with the constant's own name.
 */
public enum ConfigurationFault {

    /** The same lane {@code carrier × service × delivery_zone} is configured twice — a fault, never a choice (RULE-1). */
    DUPLICATE_LANE("the lane %s × %s × %s is configured twice, a lane is identified by that triple alone (RULE-1)"),

    /**
     * A transit row states no {@code source: configuration} — no row may claim to be measured, and no number of this slice comes
     * from a carrier (RULE-4, element 07 RULE-5).
     */
    ROW_WITHOUT_SOURCE("the transit row %s × %s × %s states source %s, every row states configuration (RULE-4)"),

    /** One answer joins two versions — a changed number is a new version, and an estimate never mixes two (RULE-5). */
    MIXED_VERSIONS("version %s and version %s are mixed into one answer, an estimate reads one version (RULE-5)");

    private final String template;

    ConfigurationFault(String template) {
        this.template = template;
    }

    /**
     * The refusal this fault states, spelt {@code <FAULT>: <what broke>} so the name travels with the message and no caller parses
     * the sentence to learn which of the three it holds.
     *
     * @param details the offending values, in the order the template names them
     * @return the refusal to throw
     */
    IllegalArgumentException refusal(Object... details) {
        return new IllegalArgumentException(name() + ": " + template.formatted(details));
    }
}
