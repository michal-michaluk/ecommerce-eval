package shop.shopping.delivery;

import java.util.Objects;

public record Lane(String carrier, String service, String deliveryZone, int days, Source source) {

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
