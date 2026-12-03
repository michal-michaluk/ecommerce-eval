package shop.shopping.delivery;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

import shop.shopping.offer.ItemAvailability;

/**
 * One seller shipment as element 07's calculation sees it — the confirmation instant, the lane it travels, the zone it goes to and
 * the items it holds (element 07 §Inputs and output).
 *
 * <p><strong>It is one shipment and the calculation answers one date for it</strong> (D22). Nothing here is a basket: no total, no
 * maximum, no count of shipments, and no second shipment to compare against — a caller that holds several builds this record once
 * per shipment and reads one answer each. That is why {@code shipmentId} is carried at all: it is what a caller joins its own
 * grouping back to, not a key this calculation reads.
 *
 * <p>{@code confirmAt} is a wall-clock instant <em>in the configuration's</em> {@code time_zone} (element 07 §Inputs), not an
 * {@link java.time.Instant} and not a zoned value: the zone is the configuration's single one, and a shipment that carried a second
 * zone would have to be converted into the first, which is exactly the host-default read this package forbids. The calculation
 * compares this time of day with the warehouse's cut-off and takes its date as the dispatch candidate; no clock is read anywhere.
 *
 * <p>{@code warehouse} comes from the offer's {@code fulfilment}, {@code carrier} and {@code service} are the lane the caller chose
 * — the policy's {@code default_lane} on a page, the customer's method once checkout offers one — and {@code deliveryZone} is the
 * destination zone those days apply to. The three of them are lookups, never claims: the transit days come from the configuration's
 * {@link Lane} row for {@code carrier × service × deliveryZone} and the cut-off from its {@link Cutoff} row for
 * {@code warehouse × carrier × service} (element 07 RULE-5, element 08 RULE-1/RULE-2).
 *
 * <p>{@code customOrder} is read as a truth value and nothing else; an item's {@link ItemAvailability} is the provider's own
 * vocabulary, the same three states element 09's wire carries, so no adapter translates a second one.
 *
 * @param shipmentId   the caller's identity for this shipment, never read by the calculation
 * @param confirmAt    the confirmation instant, read in the configuration's time zone
 * @param warehouse    the warehouse that dispatches, as the offer's {@code fulfilment} names it
 * @param carrier      the carrier of the lane the caller chose
 * @param service      that carrier's service
 * @param deliveryZone the destination zone the lane's days apply to
 * @param customOrder  whether the shipment is made to order, in which case no lane transit applies
 * @param items        the lines of the shipment with their availability — never a selection flag, never a quantity
 */
public record Shipment(
        String shipmentId,
        LocalDateTime confirmAt,
        String warehouse,
        String carrier,
        String service,
        String deliveryZone,
        boolean customOrder,
        List<Item> items) {

    /**
     * One line of a shipment: the offer the customer is buying and whether the offer may be dispatched at all.
     *
     * @param offerNumber  the offer as the provider numbers it — what a blocked reason travels with (D21)
     * @param availability the provider's availability of that offer
     */
    public record Item(String offerNumber, ItemAvailability availability) {

        public Item {
            Objects.requireNonNull(offerNumber, "offerNumber");
            Objects.requireNonNull(availability, "availability");
        }
    }

    public Shipment {
        Objects.requireNonNull(shipmentId, "shipmentId");
        Objects.requireNonNull(confirmAt, "confirmAt");
        Objects.requireNonNull(warehouse, "warehouse");
        Objects.requireNonNull(carrier, "carrier");
        Objects.requireNonNull(service, "service");
        Objects.requireNonNull(deliveryZone, "deliveryZone");
        items = List.copyOf(Objects.requireNonNull(items, "items"));
    }
}
