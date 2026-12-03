package shop.shopping.delivery;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * The living configuration every number in this slice comes from — element 08, and the whole of what the estimate reads
 * (element 07 §"Configuration the calculation reads"). Always editable, never versioned by this type's own behaviour: a changed
 * number <em>is</em> a new {@code version}, and one answer never joins two ({@link ConfigurationFault#MIXED_VERSIONS}, RULE-5).
 *
 * <p>It carries the switches it does not apply: {@code granularity} fixes a calendar date as the unit (D16), {@code quantile} the
 * percentile the days are stated at — {@code 50} for {@code p50} (D17) — and {@code cap} the horizon an operator may have stated
 * and which no answer is ever truncated by (D19, element 07 RULE-9). Carrying them here is what lets the calculation be a function
 * of configuration only; reading them as instructions is the calculation's business, and the calculation applies neither.
 *
 * <p>{@code timeZone} is the configuration's own and is mandatory: holidays are dates read in it (RULE-3) and a confirm instant
 * arrives in it, so nothing in this package falls back to the host's default zone.
 *
 * <p>The {@code transit} table is validated where it is stored, not where it is read: a lane configured twice is refused here
 * ({@link ConfigurationFault#DUPLICATE_LANE}, RULE-1) rather than answered by whichever row a lookup happened to meet first. The
 * {@code cutoffs} are likewise identified by {@code warehouse × carrier × service} (RULE-2), and each row states its own
 * {@code source: configuration} ({@link Lane.Source}, RULE-4).
 *
 * @param version             the version of this configuration; a changed number is a new one (RULE-5)
 * @param country             the country this configuration answers for, as the provider keys it
 * @param timeZone            the zone its dates and times are read in — never a default
 * @param granularity         the unit an answer states, a calendar date (D16)
 * @param quantile            the percentile the transit days are stated at, {@code 50} for {@code p50} (D17) — carried, never applied
 * @param cap                 the horizon cap the configuration states, {@link Cap#none()} in the shipped one (D19) — carried, never applied
 * @param weekendDays         the days of the week the warehouse is closed
 * @param holidays            the dates the warehouse is closed, in {@code timeZone} (RULE-3)
 * @param defaultLane         the carrier and service the PDP quotes with
 * @param defaultDeliveryZone the destination zone a page uses before a shipment names its own
 * @param cutoffs             the dispatch cut-off per {@code warehouse × carrier × service} (RULE-2)
 * @param transit             the lane table, one row per {@code carrier × service × delivery_zone} (RULE-1)
 */
public record DeliveryTimeConfiguration(
        int version,
        String country,
        ZoneId timeZone,
        Granularity granularity,
        int quantile,
        Cap cap,
        List<DayOfWeek> weekendDays,
        List<LocalDate> holidays,
        DefaultLane defaultLane,
        String defaultDeliveryZone,
        List<Cutoff> cutoffs,
        List<Lane> transit) {

    public DeliveryTimeConfiguration {
        Objects.requireNonNull(country, "country");
        Objects.requireNonNull(timeZone, "timeZone");
        Objects.requireNonNull(granularity, "granularity");
        Objects.requireNonNull(cap, "cap");
        Objects.requireNonNull(defaultLane, "defaultLane");
        Objects.requireNonNull(defaultDeliveryZone, "defaultDeliveryZone");
        weekendDays = List.copyOf(Objects.requireNonNull(weekendDays, "weekendDays"));
        holidays = List.copyOf(Objects.requireNonNull(holidays, "holidays"));
        cutoffs = List.copyOf(Objects.requireNonNull(cutoffs, "cutoffs"));
        transit = List.copyOf(Objects.requireNonNull(transit, "transit"));
        ensureOneRowPerLane(transit);
    }

    /**
     * The one version a set of configuration documents is read under (RULE-5): an estimate answers from documents of one version
     * or from none, because a date built partly from a retired number cannot be told apart from a correct one. A caller that joins
     * two reads asks here before it uses either, and a caller that joins none asks nothing: absence is the port's empty answer, not
     * a version.
     *
     * @param documents the configuration documents one answer reads, never empty
     * @return their shared version
     */
    public static int agreedVersion(List<DeliveryTimeConfiguration> documents) {
        List<DeliveryTimeConfiguration> configurations = List.copyOf(Objects.requireNonNull(documents, "documents"));
        if (configurations.isEmpty()) {
            throw new IllegalArgumentException("no configuration document is read, so one answer has no version to agree on");
        }
        int agreed = configurations.getFirst().version();
        for (DeliveryTimeConfiguration configuration : configurations) {
            if (configuration.version() != agreed) {
                throw ConfigurationFault.MIXED_VERSIONS.refusal(agreed, configuration.version());
            }
        }
        return agreed;
    }

    private static void ensureOneRowPerLane(List<Lane> transit) {
        Set<List<String>> lanes = new LinkedHashSet<>();
        for (Lane lane : transit) {
            if (!lanes.add(List.of(lane.carrier(), lane.service(), lane.deliveryZone()))) {
                throw ConfigurationFault.DUPLICATE_LANE.refusal(lane.carrier(), lane.service(), lane.deliveryZone());
            }
        }
    }

    /** The one day unit an answer states: a calendar date, never an instant (D16). */
    public enum Granularity {
        calendar_date
    }

    /**
     * The horizon cap the configuration states: {@link None} in the shipped configuration (D19), a working-day count when an
     * operator states one. No answer is ever truncated by it — element 07 RULE-9 caps nothing — so the calculation reads it only to
     * state that no cap applied.
     */
    public sealed interface Cap {

        /** No cap is configured, and none is applied (D19). */
        record None() implements Cap {
        }

        /** A cap of the given working days, carried and never applied. */
        record WorkingDays(int days) implements Cap {

            public WorkingDays {
                if (days < 1) {
                    throw new IllegalArgumentException("a horizon cap is at least one working day, got " + days);
                }
            }
        }

        /** The configured absence of a cap (D19). */
        static Cap none() {
            return new None();
        }

        /** A stated cap — configuration this slice carries and never enforces. */
        static Cap workingDays(int days) {
            return new WorkingDays(days);
        }
    }

    /**
     * The lane a page quotes with: the carrier and the service, and nothing else — the destination zone is
     * {@code defaultDeliveryZone} and the days are the {@link Lane} row that triple selects (element 07 §Inputs).
     */
    public record DefaultLane(String carrier, String service) {

        public DefaultLane {
            Objects.requireNonNull(carrier, "carrier");
            Objects.requireNonNull(service, "service");
        }
    }
}
