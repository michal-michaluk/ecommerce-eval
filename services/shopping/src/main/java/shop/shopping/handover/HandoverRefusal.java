package shop.shopping.handover;

import java.util.Objects;

import shop.shopping.offer.Availability;

public record HandoverRefusal(String offerId, Availability.Status status, boolean stale) {

    public HandoverRefusal {
        Objects.requireNonNull(offerId, "offerId");
        Objects.requireNonNull(status, "status");
    }

    public static HandoverRefusal of(String offerId, Availability availability) {
        Objects.requireNonNull(availability, "availability");
        return new HandoverRefusal(offerId, availability.status(), availability.stale());
    }
}
