package shop.shopping.checkout;

/**
 * The checkout's whole state set — {@code open}, {@code confirmed}, {@code ordered}, and no fourth (element 03 RULE-13, D25).
 *
 * <p>The paths are {@code open → confirmed → ordered} plus exactly one back-edge, {@code confirmed → open}, which only a
 * definite fulfilment refusal performs (D38). {@code confirmed} means the order is frozen and the call to fulfilment may be
 * retried — never that a call is in flight (Q-03-3); concurrency is the row's optimistic lock, not a state (basket D62).
 * {@code ordered} is irreversible (RULE-10), and there is no {@code superseded}: a newer handover re-prices the same checkout
 * (D25).
 */
enum CheckoutState {
    open,
    confirmed,
    ordered
}
