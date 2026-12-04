package shop.shopping.offer;

public class OfferUnreadable extends RuntimeException {

    public enum Reason {

        refused,

        unanswered
    }

    private final Reason reason;

    public OfferUnreadable(Reason reason, String what) {
        super(what);
        this.reason = reason;
    }

    public OfferUnreadable(Reason reason, String what, Throwable cause) {
        super(what, cause);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }

    public static <T> T required(T stated, String what) {
        if (stated == null) {
            throw new OfferUnreadable(Reason.refused, "the provider states no " + what);
        }
        return stated;
    }
}
