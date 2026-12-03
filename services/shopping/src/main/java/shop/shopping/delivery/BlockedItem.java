package shop.shopping.delivery;

import java.util.Objects;

/**
 * One line that blocks its shipment's date, and why — element 07 RULE-7 and D21: the reason travels with the offer number, never
 * with the page.
 *
 * <p>A shipment's absent date is not a statement about the whole shipment: the other lines keep their own status, and this record
 * is what lets a reader say <em>which</em> line stopped the estimate. That is the difference between "this basket cannot be
 * delivered" and "one of the two rows in this shipment is out of stock".
 *
 * <p>Only the two stock reasons are legal here ({@link EstimateReason#OUT_OF_STOCK}, {@link EstimateReason#UNAVAILABLE}): a
 * shipment-level reason — made to order, no lane, no cut-off — belongs to the answer and never to a line, so a blocked line that
 * names one is a programming error and is refused on construction rather than rendered beside an offer that has nothing to do
 * with it.
 *
 * @param offerNumber the line that blocks, as the provider numbers the offer
 * @param reason      the stock reason that line states
 */
public record BlockedItem(String offerNumber, EstimateReason reason) {

    public BlockedItem {
        Objects.requireNonNull(offerNumber, "offerNumber");
        Objects.requireNonNull(reason, "reason");
        if (reason != EstimateReason.OUT_OF_STOCK && reason != EstimateReason.UNAVAILABLE) {
            throw new IllegalArgumentException("a blocked line states a stock reason, got " + reason
                    + " — " + offerNumber + " carries no lane and no cut-off");
        }
    }

    /**
     * The blocked line a shipment's item states — the offer number and the reason its availability names.
     *
     * @param item a line whose availability refuses the hand-off
     * @return that line as a blocked item
     */
    static BlockedItem blocking(Shipment.Item item) {
        return new BlockedItem(item.offerNumber(), EstimateReason.of(item.availability()));
    }
}
