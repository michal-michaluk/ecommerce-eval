package shop.shopping.browsing;

import java.time.DateTimeException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Optional;

import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.stereotype.Component;

import shop.shopping.browsing.ProviderUnreadable.Reason;
import shop.shopping.delivery.Cutoff;
import shop.shopping.delivery.DeliveryTimeConfiguration;
import shop.shopping.delivery.DeliveryTimeConfigurationRead;
import shop.shopping.delivery.Lane;

@Component
final class ProviderConfigurationClient implements DeliveryTimeConfigurationRead {

    private static final String CONFIGURATION = "/delivery-time-configuration?country=";

    private static final String NO_CONFIGURATION = "NO_CONFIGURATION";

    private static final String CALENDAR_DATE = "calendar_date";

    private static final String NO_CAP = "none";

    private static final String PERCENTILE = "p";

    private static final String CONFIGURED = "configuration";

    private final ProviderHttpClient provider;

    ProviderConfigurationClient(ProviderHttpClient provider) {
        this.provider = provider;
    }

    @Override
    public Optional<DeliveryTimeConfiguration> read(String country) {
        if (country == null || country.isBlank()) {
            throw new IllegalArgumentException("a read names no country, got " + country);
        }
        String route = CONFIGURATION + ProviderHttpClient.encoded(country);
        return provider.answered(route, NO_CONFIGURATION)
                .map(body -> configurationOf(provider.mapped(body, Answer.class)));
    }

    private static DeliveryTimeConfiguration configurationOf(Answer answer) {
        return new DeliveryTimeConfiguration(ProviderUnreadable.required(answer.version(), "version"),
                ProviderUnreadable.required(answer.country(), "country"), zoneOf(answer.timeZone()),
                granularityOf(answer.granularity()), quantileOf(answer.quantile()), capOf(answer.cap()),
                weekendDaysOf(answer.weekendDays()), holidaysOf(answer.holidays()), laneOf(answer.defaultLane()),
                ProviderUnreadable.required(answer.defaultDeliveryZone(), "default delivery zone"),
                cutoffsOf(answer.cutoffs()), transitOf(answer.transit()));
    }

    private static ZoneId zoneOf(String stated) {
        String zone = ProviderUnreadable.required(stated, "time zone");
        try {
            return ZoneId.of(zone);
        } catch (DateTimeException noZone) {
            throw new ProviderUnreadable(Reason.refused, "the provider states the time zone " + zone + ", which no zone names", noZone);
        }
    }

    private static DeliveryTimeConfiguration.Granularity granularityOf(String stated) {
        if (CALENDAR_DATE.equals(stated)) {
            return DeliveryTimeConfiguration.Granularity.calendar_date;
        }
        throw new ProviderUnreadable(Reason.refused, "the provider states the granularity " + stated
                + ", and a calendar date is the only unit this slice answers");
    }

    private static int quantileOf(String stated) {
        String quantile = ProviderUnreadable.required(stated, "quantile");
        if (!quantile.startsWith(PERCENTILE)) {
            throw new ProviderUnreadable(Reason.refused, "the provider states the quantile " + quantile + ", which is no p<percentile>");
        }
        try {
            return Integer.parseInt(quantile.substring(PERCENTILE.length()));
        } catch (NumberFormatException noPercentile) {
            throw new ProviderUnreadable(Reason.refused, "the provider states the quantile " + quantile + ", which is no p<percentile>",
                    noPercentile);
        }
    }

    private static DeliveryTimeConfiguration.Cap capOf(String stated) {
        if (NO_CAP.equals(stated)) {
            return DeliveryTimeConfiguration.Cap.none();
        }
        throw new ProviderUnreadable(Reason.refused, "the provider states the cap " + stated
                + ", and no golden states a capped configuration");
    }

    private static List<DayOfWeek> weekendDaysOf(List<String> stated) {
        return stated == null ? List.of() : stated.stream().map(ProviderConfigurationClient::dayOf).toList();
    }

    private static DayOfWeek dayOf(String stated) {
        String day = ProviderUnreadable.required(stated, "weekend day");
        return switch (day) {
            case "MON" -> DayOfWeek.MONDAY;
            case "TUE" -> DayOfWeek.TUESDAY;
            case "WED" -> DayOfWeek.WEDNESDAY;
            case "THU" -> DayOfWeek.THURSDAY;
            case "FRI" -> DayOfWeek.FRIDAY;
            case "SAT" -> DayOfWeek.SATURDAY;
            case "SUN" -> DayOfWeek.SUNDAY;
            default -> throw new ProviderUnreadable(Reason.refused, "the provider states the weekend day " + day
                    + ", which names no day of the week");
        };
    }

    private static List<LocalDate> holidaysOf(List<String> stated) {
        return stated == null ? List.of() : stated.stream().map(ProviderConfigurationClient::dateOf).toList();
    }

    private static LocalDate dateOf(String stated) {
        String date = ProviderUnreadable.required(stated, "holiday");
        try {
            return LocalDate.parse(date);
        } catch (DateTimeParseException noDate) {
            throw new ProviderUnreadable(Reason.refused, "the provider states the holiday " + date
                    + ", which is no calendar date", noDate);
        }
    }

    private static DeliveryTimeConfiguration.DefaultLane laneOf(DefaultLane stated) {
        if (stated == null) {
            throw new ProviderUnreadable(Reason.refused, "the configuration states no default lane");
        }
        return new DeliveryTimeConfiguration.DefaultLane(
                ProviderUnreadable.required(stated.carrier(), "default lane carrier"),
                ProviderUnreadable.required(stated.service(), "default lane service"));
    }

    private static List<Cutoff> cutoffsOf(List<CutoffRow> stated) {
        return stated == null ? List.of() : stated.stream().map(ProviderConfigurationClient::cutoffOf).toList();
    }

    private static Cutoff cutoffOf(CutoffRow row) {
        return new Cutoff(ProviderUnreadable.required(row.warehouse(), "cut-off warehouse"),
                ProviderUnreadable.required(row.carrier(), "cut-off carrier"),
                ProviderUnreadable.required(row.service(), "cut-off service"), timeOf(row.time()));
    }

    private static LocalTime timeOf(String stated) {
        String time = ProviderUnreadable.required(stated, "cut-off time");
        try {
            return LocalTime.parse(time);
        } catch (DateTimeParseException noTime) {
            throw new ProviderUnreadable(Reason.refused, "the provider states the cut-off time " + time + ", which is no time of day",
                    noTime);
        }
    }

    private static List<Lane> transitOf(List<TransitRow> stated) {
        return stated == null ? List.of() : stated.stream().map(ProviderConfigurationClient::laneOf).toList();
    }

    private static Lane laneOf(TransitRow row) {
        return new Lane(ProviderUnreadable.required(row.carrier(), "transit carrier"),
                ProviderUnreadable.required(row.service(), "transit service"),
                ProviderUnreadable.required(row.deliveryZone(), "transit delivery zone"),
                ProviderUnreadable.required(row.days(), "transit days"), sourceOf(row.source()));
    }

    private static Lane.Source sourceOf(String stated) {
        return CONFIGURED.equals(stated) ? Lane.Source.configuration : null;
    }

    private record Answer(Integer version, String country, @JsonProperty("time_zone") String timeZone,
            String granularity, String quantile, String cap, @JsonProperty("weekend_days") List<String> weekendDays,
            List<String> holidays, @JsonProperty("default_lane") DefaultLane defaultLane,
            @JsonProperty("default_delivery_zone") String defaultDeliveryZone, List<CutoffRow> cutoffs,
            List<TransitRow> transit) {
    }

    private record DefaultLane(String carrier, String service) {
    }

    private record CutoffRow(String warehouse, String carrier, String service, String time) {
    }

    private record TransitRow(String carrier, String service, @JsonProperty("delivery_zone") String deliveryZone,
            Integer days, String source) {
    }
}
