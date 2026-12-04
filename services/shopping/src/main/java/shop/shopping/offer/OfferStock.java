package shop.shopping.offer;

/**
 * How many units the warehouse holds for one offer — the provider's own {@code stock{units}} (D25).
 *
 * <p>It is a separate fact from the page's {@link ItemAvailability} and never re-exported by a view type. The offer read carries
 * both and the availability states whether the hand-off is offered, while D9 keeps the count off the page — no {@code z N sztuk}
 * and no quantity capped by stock. The shape that gets it right already exists in this service: the basket's
 * {@code AvailabilityView(status, stale)} is what a page receives, and it has no count to leak.
 *
 * <p><strong>No production code reads it yet.</strong> The count is carried because the provider states it and because it is the
 * input the basket's availability decision reads once that decision moves onto this read — which it has not: spec C13 keeps the
 * basket on its own {@code OfferRecord}, spec C14 withdraws the reason D25 gave for carrying the field, and the only readers today
 * are {@code OfferContentTest} and {@code ProviderOfferReadTest}.
 *
 * <p>A count below zero stays a count and reads as none left, exactly as {@link OfferObservation.Stock.Quantity} reads it: refusing
 * a malformed answer belongs to the adapter that read it, and repairing it here would turn a malformed answer into a different
 * fact.
 *
 * <p>That decision's {@link OfferObservation.Stock} models the same warehouse fact from the other side — the reading the basket's
 * availability decision consumes, which element 13 leaves in place until the decision is re-pointed at this read. Two records for
 * one fact are the drift element 13 RULE-1 removes; this one is the offer read's, and the other survives as long as the decision
 * does.
 *
 * @param units the units the warehouse holds; zero and below mean none is left
 */
public record OfferStock(int units) {

    /**
     * Whether any unit is left — the decision the basket's availability will make from this count once it reads it here.
     *
     * @return true when at least one unit is held
     */
    public boolean someLeft() {
        return units > 0;
    }
}
