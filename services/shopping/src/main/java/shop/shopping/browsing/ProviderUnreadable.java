package shop.shopping.browsing;

class ProviderUnreadable extends RuntimeException {

    enum Reason {

        refused,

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

    Reason reason() {
        return reason;
    }

    static <T> T required(T stated, String what) {
        if (stated == null) {
            throw new ProviderUnreadable(Reason.refused, "the provider states no " + what);
        }
        return stated;
    }
}
