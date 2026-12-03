package shop.shopping.delivery;

import java.util.Objects;

/**
 * One row of the transit table: how many working days a carrier's service takes to a delivery zone — the only place a transit
 * number comes from (element 08 §Shape, element 07 RULE-5).
 *
 * <p>{@code carrier × service × deliveryZone} is the row's identity, so two rows with that triple are a configuration fault and
 * never a choice (RULE-1); the same carrier and service to a <em>different</em> zone are two lanes, which is why
 * {@code PL-domestic} at one day and {@code PL-remote} at two coexist.
 *
 * <p>{@code days} is a count of <strong>working</strong> days, never a calendar span and never zero: element 07 RULE-2 counts from
 * the day after dispatch, so a lane of {@code 0} would encode same-day delivery the calculation is forbidden to answer
 * (element 07 §Open).
 *
 * <p>{@code source} is {@link Source#configuration} on every row and is carried rather than assumed, because its absence is itself
 * a named fault ({@link ConfigurationFault#ROW_WITHOUT_SOURCE}, RULE-4): no row may claim to be measured, and this system has no
 * history to measure with (M4).
 *
 * @param carrier      the carrier this lane belongs to, as the provider spells it
 * @param service      the carrier's service within that lane
 * @param deliveryZone the destination zone the days apply to
 * @param days         working days from dispatch to delivery, at least one
 * @param source       {@link Source#configuration} on every row — never absent, never a measurement
 */
public record Lane(String carrier, String service, String deliveryZone, int days, Source source) {

    /** Where a transit number comes from — {@code configuration} is the only answer this system can give (RULE-4, M4). */
    public enum Source {
        configuration
    }

    public Lane {
        Objects.requireNonNull(carrier, "carrier");
        Objects.requireNonNull(service, "service");
        Objects.requireNonNull(deliveryZone, "deliveryZone");
        if (source != Source.configuration) {
            throw ConfigurationFault.ROW_WITHOUT_SOURCE.refusal(carrier, service, deliveryZone, source);
        }
        if (days < 1) {
            throw new IllegalArgumentException("the lane " + carrier + " × " + service + " × " + deliveryZone
                    + " states " + days + " transit days, counting starts the day after dispatch (RULE-2)");
        }
    }
}
