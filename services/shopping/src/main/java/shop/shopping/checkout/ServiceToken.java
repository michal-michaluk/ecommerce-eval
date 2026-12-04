package shop.shopping.checkout;

import java.time.Instant;

record ServiceToken(String value, Instant usableUntil) {

    boolean usableAt(Instant instant) {
        return instant.isBefore(usableUntil);
    }
}
