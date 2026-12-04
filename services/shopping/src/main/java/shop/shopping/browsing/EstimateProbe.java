package shop.shopping.browsing;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Objects;

record EstimateProbe(Clock clock, boolean honoured) {

    EstimateProbe {
        Objects.requireNonNull(clock, "clock");
    }

    LocalDateTime confirmAt(ZoneId zone, String stated) {
        Objects.requireNonNull(zone, "zone");
        return honoured && stated != null && !stated.isBlank()
                ? LocalDateTime.parse(stated.strip())
                : LocalDateTime.ofInstant(clock.instant(), zone);
    }
}
