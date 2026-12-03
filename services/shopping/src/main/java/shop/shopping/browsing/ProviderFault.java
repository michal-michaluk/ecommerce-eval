package shop.shopping.browsing;

/**
 * How {@code browsing.provider.fault} makes the provider answer — the fault-injection shape basket D38 and checkout D46
 * established, moved onto the one read all three slices share (element 13 change 3).
 *
 * <p>Four profiles and no fifth, each named for the observation it produces rather than for a mechanism: {@link #none} reads
 * what the provider answers, {@link #unreadable} states that the provider refuses the call, {@link #unavailable} that it never
 * answers at all, and {@link #priceChanged} that its answer carries a moved amount — the input {@code 422 PRICE_CHANGED} is
 * decided on once checkout re-points at this read (checkout element 08 §Formula).
 *
 * <p><strong>Every profile is reachable without a provider that fails on demand</strong>, and the first two tell themselves apart
 * where a caller can see it: a refused call is
 * {@link shop.shopping.offer.OfferUnreadable.Reason#refused} and an unanswered one
 * {@link shop.shopping.offer.OfferUnreadable.Reason#unanswered} on the offer read (the transport's own
 * {@link ProviderUnreadable} is translated there), because a dead provider and a refusing one are two observations an operator must
 * be able to separate. A fault nobody implemented is refused where it binds, so a deployment that states {@code timeout} fails
 * while the context starts.
 */
enum ProviderFault {

    /** The provider answers as element 09 states it — every read of this slice is this profile's. */
    none,

    /**
     * The provider refuses the call: an answer this slice cannot read, surfaced as
     * {@link shop.shopping.offer.OfferUnreadable.Reason#refused} (element 06 A4, D26).
     */
    unreadable,

    /**
     * The read of an <em>offer</em> obtains, and its amount moved — checkout's red run for {@code 422 PRICE_CHANGED}
     * (checkout D46). A listing's amount is a display fact no reprice compares, so the two result-set routes answer as
     * {@link #none} states them.
     */
    priceChanged,

    /**
     * The provider answers nothing — a timeout, a dead socket, a failed read — surfaced as
     * {@link shop.shopping.offer.OfferUnreadable.Reason#unanswered} (checkout D46, basket 08 §Failure mapping).
     */
    unavailable
}
