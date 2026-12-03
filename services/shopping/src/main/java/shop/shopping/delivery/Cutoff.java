package shop.shopping.delivery;

import java.time.LocalTime;
import java.util.Objects;

/**
 * One cut-off: the latest time of day a warehouse dispatches a carrier's service — the switch element 07 RULE-1 turns a confirm
 * instant into a dispatch day with (element 08 §Shape, RULE-2).
 *
 * <p>{@code warehouse × carrier × service} is the row's identity, so a confirm time is compared against <em>one</em> row: the one
 * the shipment's warehouse and the policy's lane name together. {@code time} is a {@link LocalTime} and not the wire's
 * {@code "17:50"}, because a time of day the calculation re-parses on every estimate is a string that never should have been one —
 * it is read in the configuration's time zone, and the zone is the configuration's, never a default here.
 *
 * @param warehouse the warehouse that dispatches, as the offer's {@code fulfilment} names it
 * @param carrier   the carrier the cut-off belongs to
 * @param service   the carrier's service the cut-off belongs to
 * @param time      the latest confirm time of day that still dispatches the same day
 */
public record Cutoff(String warehouse, String carrier, String service, LocalTime time) {

    public Cutoff {
        Objects.requireNonNull(warehouse, "warehouse");
        Objects.requireNonNull(carrier, "carrier");
        Objects.requireNonNull(service, "service");
        Objects.requireNonNull(time, "time");
    }
}
