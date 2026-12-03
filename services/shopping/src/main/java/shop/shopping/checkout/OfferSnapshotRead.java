package shop.shopping.checkout;

import java.util.List;

import shop.shopping.offer.OfferSnapshot;

/**
 * Element 14 §Port: the read through which this slice learns what an offer costs <strong>now</strong>, what it is called and
 * what product number it carries — the input of element 08's re-pricing (D31, basket HAND-5) and of the order composition
 * (element 12), and the two facts a handover cannot carry.
 *
 * <p>It is this slice's own port, package-private on purpose, the same shape and the same reasoning as the basket's
 * {@code OfferCatalog} (D57): the checkout declares it and an adapter in this slice implements it, so nothing outside
 * {@code shop.shopping.checkout} may name it and no other context gains a contract it never signed. It is a <em>secondary
 * port</em>, not a contract port — today's fixture is replaced by a catalogue adapter without this interface moving, which is
 * the whole point of the port (element 14 §Recommendations 4).
 *
 * <p><strong>One batched call per re-pricing.</strong> A page with twenty rows must not make twenty calls, so the operation takes
 * every offer id at once and answers about all of them (element 14 §Port; basket 08 §Port rules the same on the same provider).
 * There is no cache, no timer and no per-id read: freshness is the read's instant, and the caller decides when to ask (Q20 —
 * a pushed price is never cached and compared, the read happens on every confirm).
 *
 * <p><strong>The three ways of answering stay distinguishable, because element 08's reaction to each differs.</strong>
 *
 * <ul>
 *   <li>an id the answer <em>omits</em> is answered as {@code removed} with {@code stale: false} — the provider answered and left
 *       the offer out, which is a fact, not a failure (element 08 B-4, RULE-4);</li>
 *   <li>a read that <em>failed</em> is answered per requested id with {@link shop.shopping.offer.Availability#unreadable()} and
 *       no instant, never as a missing record and never as an exception: a failed read greys a line, it never fails the checkout
 *       (element 08 RULE-3; basket 08 A4 — an observation answers an observation);</li>
 *   <li>an offer that answered carries the price, the discount, the identifiers and the instant together, and the two amounts are
 *       the pair a re-priced line replaces the handover's price with — the arithmetic is element 08's, not this port's.</li>
 * </ul>
 *
 * <p><strong>Nothing is invented.</strong> A {@code productNumber} or a {@code name} nobody read is absent, never synthesized —
 * an invented number is an order fulfilment cannot pick and a missing one is a refusal the customer clears by retrying
 * (element 10 C5). A failed read states no amount at all, because it states what it could not find.
 */
interface OfferSnapshotRead {

    /**
     * Reads every named offer in one call.
     *
     * @param offerIds the offers the handover selected, in the order of its rows; nothing to read asks nothing of the provider
     * @return one snapshot per offer the provider answered about, in the requested order — an id left out of it is
     *         {@code removed}, and a failed read answers every requested id as {@code unreadable}
     */
    List<OfferSnapshot> read(List<String> offerIds);
}
