package shop.shopping.basket;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Objects;

record ConfirmAt(Clock clock, boolean honoured) {

    ConfirmAt {
        Objects.requireNonNull(clock, "clock");
    }

    LocalDateTime at(ZoneId zone, String stated) {
        Objects.requireNonNull(zone, "zone");
        return honoured && stated != null && !stated.isBlank()
                ? LocalDateTime.parse(stated.strip())
                : LocalDateTime.ofInstant(clock.instant(), zone);
    }
}
