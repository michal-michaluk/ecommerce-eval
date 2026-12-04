package shop.shopping.checkout;

import java.util.Objects;

import shop.shopping.offer.OfferContent;
import shop.shopping.offer.OfferUnreadable;

record OfferAnswer(String offerId, OfferContent content, OfferUnreadable.Reason failure) {

    OfferAnswer {
        if (offerId == null || offerId.isBlank()) {
            throw new IllegalArgumentException("an answer names no offerId");
        }
        if (content != null && failure != null) {
            throw new IllegalArgumentException("the answer about " + offerId
                    + " is either the content that was read or the failure that stopped it");
        }
    }

    static OfferAnswer answered(String offerId, OfferContent content) {
        Objects.requireNonNull(content, "content");
        if (!offerId.equals(content.identity().offerNumber())) {
            throw new IllegalArgumentException("the read of " + offerId + " answered about "
                    + content.identity().offerNumber());
        }
        return new OfferAnswer(offerId, content, null);
    }

    static OfferAnswer absent(String offerId) {
        return new OfferAnswer(offerId, null, null);
    }

    static OfferAnswer unreadable(String offerId, OfferUnreadable.Reason failure) {
        return new OfferAnswer(offerId, null, Objects.requireNonNull(failure, "failure"));
    }

    boolean absent() {
        return content == null && failure == null;
    }

    boolean failed() {
        return failure != null;
    }
}
