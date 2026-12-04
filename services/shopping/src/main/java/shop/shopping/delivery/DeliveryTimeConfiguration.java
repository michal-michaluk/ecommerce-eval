package shop.shopping.delivery;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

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

    public enum Granularity {
        calendar_date
    }

    public sealed interface Cap {

        record None() implements Cap {
        }

        record WorkingDays(int days) implements Cap {

            public WorkingDays {
                if (days < 1) {
                    throw new IllegalArgumentException("a horizon cap is at least one working day, got " + days);
                }
            }
        }

        static Cap none() {
            return new None();
        }

        static Cap workingDays(int days) {
            return new WorkingDays(days);
        }
    }

    public record DefaultLane(String carrier, String service) {

        public DefaultLane {
            Objects.requireNonNull(carrier, "carrier");
            Objects.requireNonNull(service, "service");
        }
    }
}
