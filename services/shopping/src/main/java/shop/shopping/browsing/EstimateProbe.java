package shop.shopping.browsing;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Objects;

/**
 * Element 12 RULE-4's probe: the confirmation instant the page quotes with — the clock's, or the caller's when the deployment
 * states that the caller may.
 *
 * <p><strong>{@code confirm_at} is not a business input.</strong> Element 07 already takes the confirmation instant as an input and
 * refuses to read a clock, and a golden cannot assert a date that moves every midnight (D26), so the golden names the instant and
 * this type decides whether the deployment honours it: with {@code browsing.estimate.confirm-at-probe} {@code true} — the local and
 * test deployments — the stated instant is the one the calculation walks from, and everywhere else it is ignored and the
 * service's one {@code Clock} answers. A production deployment that states the key has published the clock, which is why the
 * shipped {@code application.yml} defaults it to {@code false}.
 *
 * <p><strong>Both arrive as a wall-clock time in the configuration's zone</strong> (element 07 §Inputs): the probe's text is read as
 * stated, and the clock's instant is read in the configuration's own zone, so no {@code ZoneId.systemDefault()} is ever consulted
 * and the same probe answers the same date in every deployment.
 *
 * <p>The key is bound once, in {@code BrowsingConfiguration}, and this type holds the decision rather than the request: a controller
 * that branched on the flag itself would be the second place a deployment's switch is read.
 *
 * @param clock    the service's one clock, read only when the probe is not honoured
 * @param honoured whether the deployment states that a caller may name the confirmation instant
 */
record EstimateProbe(Clock clock, boolean honoured) {

    EstimateProbe {
        Objects.requireNonNull(clock, "clock");
    }

    /**
     * The instant the page quotes with.
     *
     * <p>A stated text {@code LocalDateTime} cannot read is a malformed probe and not a business input: element 12 RULE-4 names no
     * refusal for it, so it is left to {@link LocalDateTime#parse} and the service's one advice answers it {@code 400} naming
     * {@code confirm_at} — one behaviour for one parameter, and the same one the basket's routes give it.
     *
     * @param zone   the zone the estimate is read in — the configuration's {@code time_zone}
     * @param stated the request's {@code confirm_at}, absent when it names none
     * @return the stated instant when the probe is honoured, the clock's wall time in {@code zone} otherwise
     */
    LocalDateTime confirmAt(ZoneId zone, String stated) {
        Objects.requireNonNull(zone, "zone");
        return honoured && stated != null && !stated.isBlank()
                ? LocalDateTime.parse(stated.strip())
                : LocalDateTime.ofInstant(clock.instant(), zone);
    }
}
