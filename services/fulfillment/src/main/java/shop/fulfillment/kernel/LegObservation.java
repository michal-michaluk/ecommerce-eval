package shop.fulfillment.kernel;

import java.time.Instant;

public record LegObservation(Leg leg, Instant carrierTimestamp, String carrierStatus, String rawPayload) {

    public LegObservation {
        if (carrierTimestamp == null || carrierStatus == null || carrierStatus.isBlank()) {
            throw new FulfillmentException(FulfillmentException.Error.COMMAND_VALUE_MISSING, "legObservation");
        }
    }

    public static LegObservation unmapped(Instant carrierTimestamp, String carrierStatus, String rawPayload) {
        return new LegObservation(null, carrierTimestamp, carrierStatus, rawPayload);
    }
}
