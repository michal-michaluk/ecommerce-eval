package shop.fulfillment.kernel;

import java.time.Instant;

public record LegReached(Leg leg, Instant at) {
}
