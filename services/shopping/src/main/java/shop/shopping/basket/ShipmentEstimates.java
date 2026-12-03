package shop.shopping.basket;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

import shop.shopping.delivery.BlockedItem;
import shop.shopping.delivery.DeliveryEstimate;
import shop.shopping.delivery.DeliveryTimeConfiguration;
import shop.shopping.delivery.DeliveryTimeConfigurationRead;
import shop.shopping.delivery.EstimateAnswer;
import shop.shopping.delivery.EstimateReason;
import shop.shopping.delivery.Shipment;
import shop.shopping.handover.ShipmentEstimate;
import shop.shopping.offer.Availability;
import shop.shopping.offer.ItemAvailability;
import shop.shopping.offer.OfferFulfilment;

/**
 * Element 07 RULE-8 through the basket's own grouping: <strong>one {@link EstimateAnswer} per seller shipment</strong>, in the
 * order the shipments are rendered, and never a maximum, a minimum or one date for the basket (D22, element 13 RULE-3).
 *
 * <p><strong>The calculation is not here.</strong> The date is {@link DeliveryEstimate}'s — dispatch day, working-day walk, the five
 * named reasons — and this type only hands it one shipment at a time: the rows grouped by {@link BasketItem#seller()} (RULE-7), the
 * confirmation instant, the warehouse the offer's own read names, and the lane and destination zone the configuration states for a
 * basket that has chosen no method yet (the policy's {@code default_lane} and {@code default_delivery_zone}, element 07 §Inputs).
 * Nothing is aggregated afterwards: the answers leave in the order they were asked, so a date can never appear beside a shipment it
 * was not computed for.
 *
 * <p><strong>What a shipment is.</strong> One seller with at least one {@link BasketItem#counted()} row — the same rule element 04
 * prices and the view renders, stated once on the row, so the estimate list and the {@code shipments[]} list cannot count different
 * rows. A seller whose every row is deselected or {@code unavailable} has no shipment and no answer, and an empty basket reads no
 * configuration at all.
 *
 * <p><strong>When there is nothing to walk.</strong> No configuration for the country, or a shipment whose first counted offer names
 * no warehouse, has no lane to walk and states {@code NO_LEG_DATA} — the page's own answer for both (element 12 RULE-2, element 07
 * RULE-6) — with the lines that were blocked travelling beside it (D21). The checks keep element 07's order, so a blocked line names
 * its own reason first and only then does the shipment state one of its own; the answer is refused, never filled with an estimate, and
 * the basket still renders its prices and its rows.
 *
 * <p><strong>The configuration is read, never invented.</strong> {@link DeliveryTimeConfigurationRead} answers the country's document
 * and {@code 0} is the version of an answer computed under none. A country the provider holds no document for is the empty answer and
 * every shipment states {@code NO_LEG_DATA}; a provider that <em>did not answer</em> is neither, and the failure is not caught here:
 * {@code browsing.ProviderUnreadable} is that slice's own unchecked type and this one may not name it (D5, D6), so it leaves the
 * route as the framework's {@code 500} — the offer page's answer to the same failure, and honestly so: a basket that quietly stopped
 * dating its shipments would hide a dead provider behind a plausible screen. That every basket route and the handover now need a
 * readable configuration is the price of computing the date, and the missing named {@code 503} is element 12 RULE-3's to state.
 *
 * @param configurations the configuration the calculation walks — element 07's only source of numbers
 * @param offers         where each shipment ships from, read as the pull already read it (element 08 §Port)
 * @param confirmAt      the confirmation instant the answers are computed from (element 12 RULE-4)
 */
record ShipmentEstimates(DeliveryTimeConfigurationRead configurations, OfferCatalog offers, ConfirmAt confirmAt) {

    /** The one country this service sells in — the same one the offer page quotes for (element 12 §Configuration). */
    private static final String COUNTRY = "PL";

    ShipmentEstimates {
        Objects.requireNonNull(configurations, "configurations");
        Objects.requireNonNull(offers, "offers");
        Objects.requireNonNull(confirmAt, "confirmAt");
    }

    /**
     * One answer per seller shipment of these rows.
     *
     * @param items            every row of the basket, selected or not — the grouping counts the selected ones
     * @param statedConfirmAt  the request's {@code confirm_at}, absent when it names none
     * @return the shipments' answers, in the order their sellers first appear among the counted rows
     */
    List<ShipmentEstimate> of(List<BasketItem> items, String statedConfirmAt) {
        Map<String, List<BasketItem>> shipments = shipmentsOf(items);
        if (shipments.isEmpty()) {
            return List.of();
        }
        Optional<DeliveryTimeConfiguration> configuration = configurations.read(COUNTRY);
        return shipments.entrySet().stream()
                .map(shipment -> ShipmentEstimate.of(shipment.getKey(),
                        answerOf(shipment.getValue(), configuration, statedConfirmAt)))
                .toList();
    }

    /**
     * The rows grouped into one shipment per seller, in the order the sellers first appear — the grouping the view renders and the
     * estimate answers, stated once so the two lists are one list (element 07 RULE-8, element 04 §shipments).
     *
     * @param items every row of the basket, selected or not
     * @return one group per seller holding at least one counted row, in basket order
     */
    static Map<String, List<BasketItem>> shipmentsOf(List<BasketItem> items) {
        Objects.requireNonNull(items, "items");
        return items.stream()
                .filter(BasketItem::counted)
                .collect(Collectors.groupingBy(BasketItem::seller, LinkedHashMap::new, Collectors.toList()));
    }

    private EstimateAnswer answerOf(List<BasketItem> rows, Optional<DeliveryTimeConfiguration> read,
            String statedConfirmAt) {
        if (read.isEmpty()) {
            return refusedAlongTheWay(rows, null);
        }
        DeliveryTimeConfiguration configuration = read.get();
        return shipmentOf(rows, configuration, statedConfirmAt)
                .map(shipment -> new DeliveryEstimate(configuration).calculate(shipment))
                .orElseGet(() -> refusedAlongTheWay(rows, configuration));
    }

    /**
     * The shipment element 07 walks: the seller's counted rows, their confirmation instant, the lane and zone the configuration
     * states, and <strong>the warehouse the first counted row's offer names</strong>.
     *
     * <p>One warehouse per shipment is the model's own ({@link Shipment} carries one), and a seller's rows are one shipment whichever
     * warehouse each was read from — so the first counted row in basket order decides, deterministically and in the order the customer
     * built, and the goldens state it. A first row whose offer names no warehouse answers {@code NO_LEG_DATA} even when a later row
     * names one: the shipment is only as dateable as the row that opens it, which is the same answer the page gives an offer with no
     * {@code fulfilment} (element 12 RULE-2).
     *
     * @param rows       the shipment's counted rows, never empty
     * @param configuration the document the date is walked with
     * @param statedConfirmAt the request's {@code confirm_at}, absent when it names none
     * @return the shipment, or empty when its first row names no warehouse
     */
    private Optional<Shipment> shipmentOf(List<BasketItem> rows, DeliveryTimeConfiguration configuration,
            String statedConfirmAt) {
        Optional<OfferFulfilment> fulfilment = offers.fulfilmentOf(rows.getFirst().offerId())
                .filter(legs -> legs.warehouse() != null);
        LocalDateTime confirmOn = confirmAt.at(configuration.timeZone(), statedConfirmAt);
        return fulfilment.map(legs -> new Shipment(rows.getFirst().seller(), confirmOn, legs.warehouse(),
                configuration.defaultLane().carrier(), configuration.defaultLane().service(),
                configuration.defaultDeliveryZone(), legs.customOrder(), itemsOf(rows)));
    }

    /**
     * The answer of a shipment that cannot be walked: the first blocked line's reason when one is, {@code NO_LEG_DATA} otherwise —
     * element 07's own order, where a line's own state is named before the shipment's missing lane (RULE-6, RULE-7).
     */
    private static EstimateAnswer refusedAlongTheWay(List<BasketItem> rows, DeliveryTimeConfiguration configuration) {
        List<BlockedItem> blocked = blockedOf(rows);
        int version = configuration == null ? 0 : configuration.version();
        return EstimateAnswer.refused(blocked.isEmpty() ? EstimateReason.NO_LEG_DATA : blocked.getFirst().reason(), blocked,
                version);
    }

    private static List<Shipment.Item> itemsOf(List<BasketItem> rows) {
        return rows.stream()
                .map(row -> new Shipment.Item(row.offerId(), availabilityOf(row.availability().status())))
                .toList();
    }

    private static List<BlockedItem> blockedOf(List<BasketItem> rows) {
        return rows.stream()
                .filter(row -> row.availability().blocksHandover())
                .map(row -> new BlockedItem(row.offerId(), blockedReasonOf(row.availability().status())))
                .toList();
    }

    private static ItemAvailability availabilityOf(Availability.Status status) {
        return switch (status) {
            case available -> ItemAvailability.available;
            case outOfStock -> ItemAvailability.outOfStock;
            case unavailable -> ItemAvailability.unavailable;
        };
    }

    private static EstimateReason blockedReasonOf(Availability.Status status) {
        return switch (status) {
            case outOfStock -> EstimateReason.OUT_OF_STOCK;
            case unavailable -> EstimateReason.UNAVAILABLE;
            case available -> throw new IllegalArgumentException("an available row blocks no shipment, got " + status);
        };
    }
}
