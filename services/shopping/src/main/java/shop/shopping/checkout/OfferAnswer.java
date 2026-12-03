package shop.shopping.checkout;

import java.util.Objects;

import shop.shopping.offer.OfferContent;
import shop.shopping.offer.OfferUnreadable;

/**
 * One offer as the shared read answered it — the three outcomes element 08 must tell apart, and nothing element 14's port does not
 * state.
 *
 * <p><strong>It is the read's outcome, not a second offer model.</strong> The only offer facts in it are the ones
 * {@link OfferContent} carries; what the record adds is the two answers a read can give instead of a content — <em>no offer
 * carries that number</em> (the port's empty answer, element 09 RULE-2) and <em>the read obtained nothing usable</em> (its
 * {@link OfferUnreadable}, in the shared model's own words). Element 13 RULE-1 leaves one type describing an offer, and this is
 * not it: a wrapper a caller builds per read, the way the port's {@code Optional} and its declared failure already are.
 *
 * <p><strong>Why the failure is carried instead of thrown.</strong> Element 08 is a pure calculation over one answer per selected
 * offer (RULE-1, RULE-2), so the slice reads first and decides second: {@code CheckoutProcessService} catches the port's failure
 * once, per selected offer, and this record carries it into the re-pricing. Both reasons land on element 08's B-2 line — the
 * handover's pair kept, no identifiers, blocked — because the boundary is what the customer may do next and not which side
 * failed; the reason stays here so the answer an operator reads still says whether the provider refused or fell silent (element
 * 14 §Failure, D52).
 *
 * <p><strong>A read answers about the offer it was asked for.</strong> {@link #answered} refuses a content whose identity names
 * another number, because the re-pricing matches an answer to a handover row by that number: an adapter that answered about a
 * different offer would silently re-price the wrong line.
 *
 * @param offerId the offer this answer is about — the identity a handover row is matched on
 * @param content the offer as the provider stated it, present exactly when the read answered
 * @param failure why the read obtained nothing usable, present exactly when it failed
 */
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

    /**
     * The read answered about this offer.
     *
     * @param offerId the offer that was asked for
     * @param content the offer as the provider stated it, which must name that very offer
     * @return the answer the re-pricing consumes
     */
    static OfferAnswer answered(String offerId, OfferContent content) {
        Objects.requireNonNull(content, "content");
        if (!offerId.equals(content.identity().offerNumber())) {
            throw new IllegalArgumentException("the read of " + offerId + " answered about "
                    + content.identity().offerNumber());
        }
        return new OfferAnswer(offerId, content, null);
    }

    /**
     * The provider answered and holds no such offer — the port's empty answer, which is {@code removed} and never a failure.
     *
     * @param offerId the offer that was asked for
     * @return the answer the re-pricing consumes
     */
    static OfferAnswer absent(String offerId) {
        return new OfferAnswer(offerId, null, null);
    }

    /**
     * The read obtained nothing usable.
     *
     * @param offerId the offer that was asked for
     * @param failure whether the provider refused or never answered
     * @return the answer the re-pricing consumes
     */
    static OfferAnswer unreadable(String offerId, OfferUnreadable.Reason failure) {
        return new OfferAnswer(offerId, null, Objects.requireNonNull(failure, "failure"));
    }

    /**
     * Whether the provider answered and holds no such offer — the empty answer, which is {@code removed} and never a failure.
     *
     * @return true when no content and no failure were answered
     */
    boolean absent() {
        return content == null && failure == null;
    }

    /**
     * Whether the read failed — timeout, {@code 5xx}, {@code 401}/{@code 403}, an unreadable body, or no answer at all. The reason
     * stays on the answer for the operator's log; element 08 draws no line state from it.
     *
     * @return true when this answer carries a failure
     */
    boolean failed() {
        return failure != null;
    }
}
