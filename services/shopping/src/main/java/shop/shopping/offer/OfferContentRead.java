package shop.shopping.offer;

import java.util.Optional;

/**
 * The one way this context reads an offer — the port element 13 change 1 puts in place of the basket's {@code OfferRecord} and
 * the checkout's {@code OfferSnapshot} (element 13 RULE-1).
 *
 * <p>It lives in {@code offer/} because it is the seam every slice meets an offer through: {@code browsing} implements it with the
 * provider adapter of element 09, and {@code basket} and {@code checkout} consume it, so all three name one read and one answer.
 * Nothing else crosses: the answer is {@link OfferContent} and a value object carries no slice's opinion.
 *
 * <p>Element 13 RULE-1 wants one type describing an offer read, and this is it — {@code basket}'s {@code OfferRecord} and
 * {@code checkout}'s {@code OfferSnapshot} are the two it replaces. Their retirement is element 13's own change, made where their
 * consumers are re-pointed: this package declares the successor and deletes nothing, so a slice still reading the old shape
 * compiles until its element claims it.
 *
 * <p>It is a read and only a read. No operation on it reserves, holds or caps anything (R6, DoD17): a count of units travels on
 * {@link OfferContent#stock()} for the basket's availability decision, and a reservation would need the warehouse, which no read
 * touches.
 *
 * <p><strong>An unknown offer is an empty answer, never an invented one.</strong> The provider refuses an offer it does not hold
 * with a named {@code 404 OFFER_NOT_FOUND} (element 09 RULE-2); the adapter surfaces that refusal here as an empty
 * {@link Optional} and the caller turns it into its own named answer — the page's {@code OFFER_NOT_FOUND} (element 12) or the
 * basket's keep-what-you-know (element 08 §Failure mapping). Absence is expressed once, so no caller has to tell an empty object
 * from a missing one.
 *
 * <p>There is no cache and no timer behind it: freshness is event-driven and the caller decides when to ask (Q23, D25).
 */
public interface OfferContentRead {

    /**
     * Reads one offer whole.
     *
     * @param offerNumber the offer's number, the identity of every read — never blank
     * @return the offer as the provider states it, or empty when no offer carries that number
     */
    Optional<OfferContent> read(String offerNumber);
}
