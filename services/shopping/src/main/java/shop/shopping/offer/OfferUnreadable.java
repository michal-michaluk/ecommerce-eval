package shop.shopping.offer;

/**
 * The read of an offer obtained no answer this context can use — nothing at all, a status the route's contract does not state, a
 * body that does not map, or a read the provider's configured fault refuses (element 09 §Contract, RULE-2).
 *
 * <p><strong>It is declared where the port is, so a consumer names no slice.</strong> {@link OfferContentRead} is the seam every
 * slice meets an offer through, so its failure belongs beside it: a slice that reads offers catches this type, and no
 * {@code browsing} type appears in a slice's signature (element 13 RULE-2, {@code structure.concept-package-value-objects-only}).
 * It is plain Java — no HTTP type, header or body travels on it — so it lives in the shared model exactly as {@link OfferContent}
 * does.
 *
 * <p><strong>It is not a refusal, and it is not absence.</strong> An offer nobody sells is answered as an empty
 * {@link java.util.Optional}, because the provider names that with a {@code 404} and a code of its own; a provider that did not
 * answer says nothing about what exists, so an empty answer here would be a claim the provider never made. It is therefore a
 * failure, and a caller decides what a failed read means — the basket keeps what it knows, the checkout greys the line and blocks
 * the order, the page answers its own refusal (basket 08 §Failure mapping, element 12 RULE-3).
 *
 * <p><strong>Two reasons, and a caller branches on {@link #reason()}</strong>, never on a message: the provider either refused —
 * an answer arrived and this context cannot read it — or it did not answer at all. Keeping the two apart is what lets a dead
 * provider tell itself apart from a refusing one in a log, and it is the distinction the retired fixtures' {@code unreadable} and
 * {@code unavailable} fault profiles stated separately (basket D38, checkout D46).
 *
 * <p>It is unchecked because it is not a recovery point: no adapter catches it, and no read re-tries inside the request.
 */
public class OfferUnreadable extends RuntimeException {

    /** Which of the two things happened, as the caller sees it. */
    public enum Reason {

        /** An answer arrived and this context cannot read it: another status, another code, a body that does not map. */
        refused,

        /** No answer arrived at all: a timeout, an unreadable stream, a socket that is not there. */
        unanswered
    }

    private final Reason reason;

    /**
     * A read that obtained nothing usable.
     *
     * @param reason which of the two things happened
     * @param what   what could not be read, in the provider's vocabulary — the message an operator reads in a log
     */
    public OfferUnreadable(Reason reason, String what) {
        super(what);
        this.reason = reason;
    }

    /**
     * A read that obtained nothing usable, keeping the transport's own cause.
     *
     * @param reason which of the two things happened
     * @param what   what could not be read, in the provider's vocabulary
     * @param cause  the failure that ended the read
     */
    public OfferUnreadable(Reason reason, String what, Throwable cause) {
        super(what, cause);
        this.reason = reason;
    }

    /**
     * Which of the two things happened — the value a caller branches on, so no caller matches on a message.
     *
     * @return whether the provider refused or never answered
     */
    public Reason reason() {
        return reason;
    }

    /**
     * The component a document states nothing about, as the failure that component's absence is — every read maps a document
     * whole, so a required component the provider withheld is an answer this context cannot read rather than a value that became
     * {@code null}.
     *
     * @param stated what the provider stated, possibly {@code null}
     * @param what   the component's name in the provider's vocabulary
     * @param <T>    the component's type
     * @return the stated value, never {@code null}
     */
    public static <T> T required(T stated, String what) {
        if (stated == null) {
            throw new OfferUnreadable(Reason.refused, "the provider states no " + what);
        }
        return stated;
    }
}
