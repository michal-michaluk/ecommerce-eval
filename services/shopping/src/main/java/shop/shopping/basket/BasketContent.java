package shop.shopping.basket;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.fasterxml.jackson.annotation.JsonProperty;

import shop.shopping.delivery.BlockedItem;
import shop.shopping.delivery.EstimateReason;
import shop.shopping.handover.ShipmentEstimate;
import shop.shopping.money.Money;
import shop.shopping.money.Totals;
import shop.shopping.offer.Availability;

/**
 * The whole basket as the screen reads it — content, totals and one delivery estimate per shipment in one payload (element 07
 * §Read shape, element 01, D10). It is the shape of record of steps 2–22 of {@code prototypes/basket-api.prove.md}: every route that
 * answers a basket answers this record, so no client ever composes two calls to render one screen.
 *
 * <p>What it renders is what the aggregate stores, never a second opinion: the rows in the order the basket holds them, the
 * price and the flattened discount of each with their kinds stated (D22, D40), the line total the row is worth here, and the
 * availability element 06 decided — narrowed to {@code status} and {@code stale}, because the reason behind a status is the
 * basket's business and not the client's (element 06 §Interface).
 *
 * <p>A {@code shipment} is one seller with at least one counted row (RULE-7, D8), and a counted row is what element 04 counts:
 * selected and not {@code unavailable} (D18, D33). The two must agree or the shipments would not add up to the totals, so the
 * filter restates element 04's own rule and nothing else. {@code delivery} is the rate of that one shipment, and the basket's
 * {@code delivery} is the sum of those rates.
 *
 * <p><strong>{@code deliveryEstimates} answers one shipment at a time</strong> (element 07 RULE-8, element 13 RULE-3): one entry
 * per rendered shipment, in the same order, each carrying the date element 07 computed for <em>that</em> seller's rows with the stages
 * that produced it — or the reason there is none and the lines that stopped it (D18, D21). There is no basket-level date, no latest
 * day and no window: two shipments are two entries, and an empty basket states an empty list rather than a null nobody can index.
 *
 * @param basketId          the identity every path carries (RULE-1)
 * @param state             whether the basket is still editable
 * @param currency          the one currency the basket holds (element 03 RULE-2)
 * @param items             every row the basket holds, selected or not, in the order they were added
 * @param shipments         one seller group per counted seller, in the order the basket first names it
 * @param totals            what the selection is worth, as element 04 computed it
 * @param deliveryEstimates when each shipment arrives, one entry per entry of {@code shipments} and in that order
 */
record BasketContent(
        String basketId,
        BasketState state,
        String currency,
        List<Item> items,
        List<Shipment> shipments,
        Totals totals,
        List<DeliveryEstimateView> deliveryEstimates) {

    BasketContent {
        Objects.requireNonNull(basketId, "basketId");
        Objects.requireNonNull(state, "state");
        Objects.requireNonNull(currency, "currency");
        Objects.requireNonNull(items, "items");
        Objects.requireNonNull(shipments, "shipments");
        Objects.requireNonNull(totals, "totals");
        Objects.requireNonNull(deliveryEstimates, "deliveryEstimates");
        items = List.copyOf(items);
        shipments = List.copyOf(shipments);
        deliveryEstimates = List.copyOf(deliveryEstimates);
    }

    /**
     * The payload of one basket.
     *
     * @param basket           the aggregate's own snapshot
     * @param totals           element 04's four amounts for the same snapshot
     * @param estimates        element 07's answers for the same rows, one per seller shipment
     * @param shipmentDelivery what one seller shipment costs on the channel the customer arrived by
     * @return the payload every basket route answers
     */
    static BasketContent of(Basket basket, Totals totals, List<ShipmentEstimate> estimates, Money shipmentDelivery) {
        Objects.requireNonNull(basket, "basket");
        Objects.requireNonNull(totals, "totals");
        Objects.requireNonNull(estimates, "estimates");
        Objects.requireNonNull(shipmentDelivery, "shipmentDelivery");
        return new BasketContent(basket.basketId().value(), basket.state(), basket.currency(),
                basket.items().stream().map(BasketContent::itemOf).toList(),
                shipmentsOf(basket.items(), shipmentDelivery), totals,
                estimates.stream().map(DeliveryEstimateView::of).toList());
    }

    private static Item itemOf(BasketItem item) {
        Money currentPrice = item.lastKnown().currentPrice();
        return new Item(item.offerId(), item.seller(), item.lastKnown().title(), item.lastKnown().picture(),
                item.quantity(), item.selected(), AvailabilityView.of(item.availability()), currentPrice,
                item.lastKnown().discount(), currentPrice.times(item.quantity()));
    }

    private static List<Shipment> shipmentsOf(List<BasketItem> items, Money shipmentDelivery) {
        return ShipmentEstimates.shipmentsOf(items).entrySet().stream()
                .map(shipment -> shipmentOf(shipment, shipmentDelivery))
                .toList();
    }

    private static Shipment shipmentOf(Map.Entry<String, List<BasketItem>> shipment, Money delivery) {
        List<BasketItem> rows = shipment.getValue();
        return new Shipment(shipment.getKey(), rows.stream().map(BasketItem::offerId).toList(),
                rows.stream()
                        .map(row -> row.lastKnown().currentPrice().times(row.quantity()))
                        .reduce(Money.zero(delivery.currency()), Money::plus),
                delivery);
    }

    /**
     * One row as the screen renders it (element 01 RULE-3): the offer, the shipment it belongs to, one title, one picture, the
     * quantity, whether the customer selected it, what element 06 decided, and the three amounts of the line. {@code lineTotal}
     * is the price at the quantity — what the row is worth here, not a unit price (D8).
     *
     * @param offerId      the offer the row stands for
     * @param seller       the seller, which is the shipment the row is grouped into
     * @param title        the product title
     * @param picture      the one picture the row shows
     * @param quantity     how many units, always at least one
     * @param selected     whether the customer's selection covers this row
     * @param availability the outcome and its freshness, never re-derived by a client
     * @param currentPrice the price one unit is sold at
     * @param discount     the catalog's flattened discount, reported and never subtracted twice
     * @param lineTotal    {@code currentPrice} at {@code quantity}
     */
    record Item(
            String offerId,
            String seller,
            String title,
            String picture,
            int quantity,
            boolean selected,
            AvailabilityView availability,
            Money currentPrice,
            Money discount,
            Money lineTotal) {
    }

    /**
     * One seller's shipment: whose it is, which rows cross, what they are worth and what delivering them costs (RULE-7, D8).
     *
     * @param seller       the seller every row of the group belongs to
     * @param items        the offers that cross, in the order the basket holds them
     * @param productValue the rows' line totals, summed
     * @param delivery     one rate for this shipment
     */
    record Shipment(String seller, List<String> items, Money productValue, Money delivery) {
    }

    /**
     * Element 06's decision as the wire carries it: the outcome and whether the read behind it is stale. The reason stays in
     * the service — a client renders a status, it never branches on why (element 01 §States).
     *
     * @param status the outcome
     * @param stale  whether what the row shows is last-known rather than freshly read
     */
    record AvailabilityView(Availability.Status status, boolean stale) {

        static AvailabilityView of(Availability availability) {
            return new AvailabilityView(availability.status(), availability.stale());
        }
    }

    /**
     * One shipment's delivery answer as the wire carries it: the seller it belongs to, the date element 07 computed for it with the
     * stages that produced it, or the reason there is none and the lines that stopped it (element 07 §Inputs and output, D18, D21).
     *
     * <p><strong>The names are element 07's own.</strong> {@code eta_date}, {@code dispatch_day} and {@code blocked_items} are spelled
     * as the offer page spells the same facts (element 06's sentence, element 12), so a client that renders a date reads one vocabulary
     * whichever route answered it; the basket's own {@code offerId} would be a third name for a number element 04 calls
     * {@code offer_number}.
     *
     * <p>A dated answer carries no reason and no blocked line, and a refusal carries no stage of a computation — the pairing
     * {@link ShipmentEstimate} already enforces, restated on the wire and never re-derived here.
     *
     * @param seller       the seller whose shipment this is — the identity {@code shipments[]} states
     * @param etaDate      the day the customer is quoted, absent when there is none
     * @param dispatchDay  the day the warehouse hands over, absent when there is no date
     * @param transitDays  the lane's working days, absent when there is no date
     * @param calendar     the working-day projection walked ({@code PL-2026w48}), absent when there is no date
     * @param reason       why there is no date, absent exactly when there is one
     * @param blockedItems the lines that blocked the date, empty when none did
     */
    record DeliveryEstimateView(
            String seller,
            @JsonProperty("eta_date") LocalDate etaDate,
            @JsonProperty("dispatch_day") LocalDate dispatchDay,
            @JsonProperty("transit_days") Integer transitDays,
            String calendar,
            EstimateReason reason,
            @JsonProperty("blocked_items") List<BlockedLine> blockedItems) {

        DeliveryEstimateView {
            Objects.requireNonNull(seller, "seller");
            Objects.requireNonNull(blockedItems, "blockedItems");
            blockedItems = List.copyOf(blockedItems);
        }

        static DeliveryEstimateView of(ShipmentEstimate estimate) {
            return new DeliveryEstimateView(estimate.seller(), estimate.etaDate(), estimate.dispatchDay(),
                    estimate.transitDays(), estimate.calendar(), estimate.reason(),
                    estimate.blockedItems().stream().map(BlockedLine::of).toList());
        }

        /**
         * One line that blocked its shipment's date: the offer as the provider numbers it, and the stock reason it states (D21).
         *
         * @param offerNumber the line that blocks
         * @param reason      {@code OUT_OF_STOCK} or {@code UNAVAILABLE}, never a shipment-level reason
         */
        record BlockedLine(@JsonProperty("offer_number") String offerNumber, EstimateReason reason) {

            BlockedLine {
                Objects.requireNonNull(offerNumber, "offerNumber");
                Objects.requireNonNull(reason, "reason");
            }

            static BlockedLine of(BlockedItem item) {
                return new BlockedLine(item.offerNumber(), item.reason());
            }
        }
    }
}
