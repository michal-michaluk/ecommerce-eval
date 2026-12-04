package shop.shopping.delivery;

import java.time.LocalTime;
import java.util.Objects;

public record Cutoff(String warehouse, String carrier, String service, LocalTime time) {

    public Cutoff {
        Objects.requireNonNull(warehouse, "warehouse");
        Objects.requireNonNull(carrier, "carrier");
        Objects.requireNonNull(service, "service");
        Objects.requireNonNull(time, "time");
    }
}
