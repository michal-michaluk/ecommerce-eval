package shop.shopping.basket;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Objects;

/**
 * Element 12 RULE-4's probe as the basket reads it: the confirmation instant its estimates are computed from — the clock's, or the
 * caller's when the deployment states that the caller may.
 *
 * <p><strong>{@code confirm_at} is not a business input.</strong> Element 07 already takes the confirmation instant as an input and
 * refuses to read a clock, and a golden cannot assert a date that moves every midnight (D26), so the golden names the instant and
 * this type decides whether the deployment honours it: with {@code browsing.estimate.confirm-at-probe} {@code true} — the local and
 * test deployments — the stated instant is the one the calculation walks from, and everywhere else it is ignored and the service's
 * one {@code Clock} answers.
 *
 * <p><strong>The decision is the offer route's, read again here.</strong> {@code browsing.EstimateProbe} holds the same rule for the
 * page, and the two cannot share one type: a slice is closed against its neighbours (D5, D6), so a shared probe would have to live in
 * a shared model package, and {@code delivery/} owns no such type. The key is one and its meaning is one — a second reader of the
 * same switch is what makes the basket and the page quote the same instant, not two rules.
 *
 * <p>Both arrive as a wall-clock time in the configuration's zone (element 07 §Inputs): the probe's text is read as stated, and the
 * clock's instant is read in the configuration's own zone, so no {@code ZoneId.systemDefault()} is ever consulted and the same probe
 * answers the same date in every deployment.
 *
 * @param clock    the service's one clock, read only when the probe is not honoured
 * @param honoured whether the deployment states that a caller may name the confirmation instant
 */
record ConfirmAt(Clock clock, boolean honoured) {

    ConfirmAt {
        Objects.requireNonNull(clock, "clock");
    }

    /**
     * The instant the basket's estimates are computed from.
     *
     * <p>A stated text {@code LocalDateTime} cannot read is a malformed probe and not a business input: element 12 RULE-4 names
     * no refusal for it, so it is left to {@link LocalDateTime#parse} and answers the framework's error exactly as the offer
     * route does — one behaviour for one parameter, and a code the specification would have to name before either route answers it.
     *
     * @param zone   the zone the estimate is read in — the configuration's {@code time_zone}
     * @param stated the request's {@code confirm_at}, absent when it names none
     * @return the stated instant when the probe is honoured, the clock's wall time in {@code zone} otherwise
     */
    LocalDateTime at(ZoneId zone, String stated) {
        Objects.requireNonNull(zone, "zone");
        return honoured && stated != null && !stated.isBlank()
                ? LocalDateTime.parse(stated.strip())
                : LocalDateTime.ofInstant(clock.instant(), zone);
    }
}
