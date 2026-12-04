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
 * {@code checkout}'s {@code OfferSnapshot} are the two it replaces. The checkout's is retired: it read offers through its own
 * port and now reads them here. The basket slice still reads {@code OfferRecord} — its catalogue port, its configuration and the
 * availability decision — and it survives until that decision is re-pointed at this read, because the basket's fixture answers a
 * per-read sequence this port does not carry.
 *
 * <p>It is a read and only a read. No operation on it reserves, holds or caps anything (R6, DoD17): a count of units travels on
 * {@link OfferContent#stock()}, which no production code reads while the basket's availability decision reads its own observation
 * (spec C14) and is the field the decision will read once it moves here, and a reservation would need the warehouse, which no read
 * touches.
 *
 * <p><strong>An unknown offer is an empty answer, never an invented one.</strong> The provider refuses an offer it does not hold
 * with a named {@code 404 OFFER_NOT_FOUND} (element 09 RULE-2); the adapter surfaces that refusal here as an empty
 * {@link Optional} and the caller turns it into its own named answer — the page's {@code OFFER_NOT_FOUND} (element 12) or the
 * basket's keep-what-you-know (element 08 §Failure mapping). Absence is expressed once, so no caller has to tell an empty object
 * from a missing one.
 *
 * <p>There is no cache and no timer behind it: freshness is event-driven and the caller decides when to ask (Q23, D25).
 *
 * <p><strong>A read that obtained nothing usable says so here, once.</strong> {@link OfferUnreadable} is declared on this
 * operation rather than left to the adapter that implements it, so a consumer catches the failure of the read it called and names
 * no slice: {@code browsing} answers it, {@code basket} and {@code checkout} decide what it means to them (element 13 RULE-2).
 * The failure is the only other thing that leaves a read — an offer nobody sells is the empty answer above, never a failure, and
 * a failure is never an empty answer.
 */
public interface OfferContentRead {

    /**
     * Reads one offer whole.
     *
     * @param offerNumber the offer's number, the identity of every read — never blank
     * @return the offer as the provider states it, or empty when no offer carries that number
     * @throws OfferUnreadable when the read obtained no answer this context can use — {@code refused} when an answer arrived and
     *                         cannot be read, {@code unanswered} when no answer arrived at all
     */
    Optional<OfferContent> read(String offerNumber) throws OfferUnreadable;
}
