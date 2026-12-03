package shop.shopping.browsing;

/**
 * The provider answered something this slice cannot read — nothing at all, a status the route's contract does not state, a body
 * that does not map, a component the document withheld, or a read the configured {@link ProviderFault} refuses (element 09
 * §Contract, RULE-2).
 *
 * <p><strong>It is not a refusal, and it is not absence.</strong> An offer nobody sells and a country nobody configured are
 * answered as an empty {@link java.util.Optional} by their ports, because the provider names both with a {@code 404} and a code
 * of its own; a provider that did not answer says nothing about what exists, so an empty answer here would be a claim the provider
 * never made. It is therefore a failure, and a caller decides what a failed read means — the basket keeps what it knows, the
 * checkout blocks the line, the page answers its own {@code 503} (basket 08 §Failure mapping, element 12 RULE-3).
 *
 * <p><strong>Two reasons, and a caller branches on {@link #reason()}</strong>, never on a message: the provider either refused —
 * an answer arrived and this slice cannot read it — or it did not answer at all. The distinction is the one the two fault profiles
 * of the retired fixtures state separately ({@code unreadable} against {@code unavailable}, basket D38, checkout D46), and keeping
 * it makes a dead provider tell itself apart from a refused one.
 *
 * <p><strong>It is the slice's own name, not the service's.</strong> {@link shop.shopping.error.ShoppingException} carries the
 * refusals of a client's request and names them in the codes a client branches on ({@code error-handling.md}, D48); a provider
 * outage is an adapter's observation of a foreign system, so it keeps the vocabulary it was read with. No HTTP type, header or
 * body travels on it: the status is named in the message as the number an operator reads in a log, and {@link #reason()} is the
 * only value a caller matches.
 *
 * <p><strong>It stops at this package's edge.</strong> It is the transport's failure and the two reads that are this slice's own
 * throw it; the offer read does not, because its port is shared: {@link ProviderOfferClient} translates both reasons into
 * {@link shop.shopping.offer.OfferUnreadable}, which is the failure {@code offer/OfferContentRead} declares and the one a consumer
 * of another slice catches without naming {@code browsing} (element 13 RULE-2).
 *
 * <p>It is unchecked because it is not a recovery point: no adapter catches it, and no read re-tries inside the request.
 */
class ProviderUnreadable extends RuntimeException {

    /** Which of the two things happened, as the caller sees it. */
    enum Reason {

        /** An answer arrived and this slice cannot read it: another status, another code, a body that does not map. */
        refused,

        /** No answer arrived at all: a timeout, an unreadable stream, a socket that is not there. */
        unanswered
    }

    private final Reason reason;

    ProviderUnreadable(Reason reason, String what) {
        super(what);
        this.reason = reason;
    }

    ProviderUnreadable(Reason reason, String what, Throwable cause) {
        super(what, cause);
        this.reason = reason;
    }

    /**
     * Which of the two things happened — the value a caller branches on, so no caller matches on a message.
     *
     * @return whether the provider refused or never answered
     */
    Reason reason() {
        return reason;
    }

    /**
     * The component a document states nothing about, as the failure that component's absence is — every read maps a document whole,
     * so a required component the provider withheld is an answer this slice cannot read rather than a value that became null.
     *
     * @param stated what the provider stated, possibly {@code null}
     * @param what   the component's name in the provider's vocabulary
     * @param <T>    the component's type
     * @return the stated value, never {@code null}
     */
    static <T> T required(T stated, String what) {
        if (stated == null) {
            throw new ProviderUnreadable(Reason.refused, "the provider states no " + what);
        }
        return stated;
    }
}
