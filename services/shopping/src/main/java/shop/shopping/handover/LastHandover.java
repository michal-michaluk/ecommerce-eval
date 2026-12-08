package shop.shopping.handover;

import java.time.Instant;
import java.util.Objects;

public record LastHandover(long revision, String contentDigest, String handoverId, Instant createdAt) {

    public LastHandover {
        Objects.requireNonNull(contentDigest, "contentDigest");
        Objects.requireNonNull(handoverId, "handoverId");
        Objects.requireNonNull(createdAt, "createdAt");
    }
}
