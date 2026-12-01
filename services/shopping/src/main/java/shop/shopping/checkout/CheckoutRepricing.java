package shop.shopping.checkout;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import shop.shopping.delivery.DeliveryMethod;
import shop.shopping.offer.Availability;
import shop.shopping.handover.Handover;
import shop.shopping.money.Money;
import shop.shopping.money.Totals;
import shop.shopping.offer.OfferSnapshot;

/**
 * Element 08: the re-pricing of an accepted handover against the offer read — a pure, stateless calculation that stores nothing,
 * emits no event and answers the same numbers for the same inputs (D31, basket HAND-5, RULE-1).
 *
 * <p>{@code reprice} takes the handover the basket composed, one answer per selected offer and the method the customer chose, and
 * answers a {@link Repricing}: per line the price now against the price the basket showed, then the four repriced totals and the
 * three signed differences against the handover's own (Recommendation 1). It never asks twice, never broadens the read and never
 * re-reads the basket (RULE-2), and it reads the handover without writing to it — the payload is immutable and no stock is
 * reserved.
 *
 * <p><strong>The three answers per line, and no fourth.</strong> A read stating a price in the handover's currency is
 * {@link RepricedLine.State#repriced} and its pair replaces the handover's (B-1); a read that states no price — which is what a
 * failed read does, D52 — or states one in another currency is {@link RepricedLine.State#stale} and the handover's pair is kept,
 * so a price that could not be read is never reported as a change and nothing is converted (B-2, B-3, RULE-3); an offer that is not
 * for sale — an explicit {@code removed} answer or an id the answer omitted — is {@link RepricedLine.State#unavailable}, contributes
 * {@code 0} and blocks the order (B-4, RULE-4). An {@code outOfStock} answer still states a price, so that row is re-priced and the
 * stock stays element 09's question.
 *
 * <p><strong>The money.</strong> Every amount is a {@link Money} in the handover's one currency and every step is integer
 * arithmetic in fine units: {@code productValue} is the sum of the line totals and is never re-derived from a price minus a
 * discount (RULE-1), {@code delivery} is the chosen method's {@code price} and <em>replaces</em> the handover's rate instead of
 * being added to it (RULE-5, D16), {@code discountValue} passes through unchanged because checkout holds no discount rule (D5), and
 * {@code totalWithDelivery} is their sum. No step rounds — the single rounding step is the {@code pl-PL} render, where the delivery
 * is drawn last as {@code round(total) − round(productValue)} (RULE-7) — so the three amounts are exposed exactly as computed.
 *
 * <p><strong>The blocked set.</strong> {@link Repricing#blocked()} carries the offer ids of the {@code unavailable} lines and of
 * the lines the read left without a {@code productNumber}/{@code name} — in practice the {@code stale} row of a failed read — which
 * is the one guard condition element 10 C5 raises to {@code OFFER_DETAILS_MISSING} (RULE-3, RULE-4, Recommendation 2). A
 * {@code repriced} row always states both identifiers, because only an answering read can state a price in the handover's currency
 * (element 14 §Port), so that branch cannot block; it is checked anyway rather than assumed, so an uncomposable line never passes.
 */
final class CheckoutRepricing {

    private CheckoutRepricing() {
    }

    /**
     * Re-prices one handover.
     *
     * @param handover     the accepted payload — its rows, its totals and its one currency (RULE-1)
     * @param offerReads   one answer per offer the read answered about; an id left out of it is {@code removed} (element 14 §Port)
     * @param chosenMethod the method the customer chose, absent while none is chosen — then the handover's delivery rate stands
     * @return the per-line answers, the four repriced totals, the three differences and the ids that block the order
     */
    static Repricing reprice(Handover handover, List<OfferSnapshot> offerReads, DeliveryMethod chosenMethod) {
        Objects.requireNonNull(handover, "handover");
        Map<String, OfferSnapshot> reads = byOffer(offerReads);
        List<RepricedLine> lines = handover.selection().stream()
                .map(line -> repricedLineOf(line, reads.get(line.offerId()), handover.currency()))
                .toList();
        Totals totals = totalsOf(handover, lines, chosenMethod);
        return new Repricing(lines, totals, differenceOf(totals, handover.totals()), blockedOf(lines));
    }

    private static RepricedLine repricedLineOf(Handover.Line line, OfferSnapshot read, String currency) {
        if (read == null || read.availability().reason() == Availability.Reason.removedFromOffer) {
            return unavailable(line, currency);
        }
        if (isNotUsable(read, currency)) {
            return stale(line, read);
        }
        return repriced(line, read);
    }

    /** A failed read states no price (D52) and an answer in another currency is never converted, so neither may be used. */
    private static boolean isNotUsable(OfferSnapshot read, String currency) {
        return read.currentPrice() == null || !read.currentPrice().currency().equals(currency);
    }

    private static RepricedLine repriced(Handover.Line line, OfferSnapshot read) {
        return new RepricedLine(line.offerId(), read.productNumber(), read.name(), line.seller(), line.quantity(),
                line.currentPrice(), read.currentPrice(), read.discount(), read.currentPrice().times(line.quantity()),
                RepricedLine.State.repriced);
    }

    private static RepricedLine stale(Handover.Line line, OfferSnapshot read) {
        return new RepricedLine(line.offerId(), read.productNumber(), read.name(), line.seller(), line.quantity(),
                line.currentPrice(), line.currentPrice(), line.discount(), line.lineTotal(), RepricedLine.State.stale);
    }

    private static RepricedLine unavailable(Handover.Line line, String currency) {
        return new RepricedLine(line.offerId(), null, null, line.seller(), line.quantity(),
                line.currentPrice(), line.currentPrice(), line.discount(), Money.zero(currency),
                RepricedLine.State.unavailable);
    }

    private static Totals totalsOf(Handover handover, List<RepricedLine> lines, DeliveryMethod chosenMethod) {
        Money productValue = lines.stream().map(RepricedLine::lineTotal)
                .reduce(Money.zero(handover.currency()), Money::plus);
        Money delivery = chosenMethod == null ? handover.totals().delivery() : chosenMethod.price();
        return new Totals(productValue, handover.totals().discountValue(), delivery,
                productValue.plus(delivery));
    }

    private static Difference differenceOf(Totals repriced, Totals handover) {
        return new Difference(
                Difference.Movement.between(repriced.productValue(), handover.productValue()),
                Difference.Movement.between(repriced.delivery(), handover.delivery()),
                Difference.Movement.between(repriced.totalWithDelivery(), handover.totalWithDelivery()));
    }

    private static List<String> blockedOf(List<RepricedLine> lines) {
        return lines.stream().filter(CheckoutRepricing::cannotBeOrdered).map(RepricedLine::offerId).distinct().toList();
    }

    private static boolean cannotBeOrdered(RepricedLine line) {
        return line.state() == RepricedLine.State.unavailable
                || line.productNumber() == null
                || line.name() == null;
    }

    private static Map<String, OfferSnapshot> byOffer(List<OfferSnapshot> offerReads) {
        Map<String, OfferSnapshot> reads = new LinkedHashMap<>();
        for (OfferSnapshot read : Objects.requireNonNull(offerReads, "offerReads")) {
            if (read == null) {
                throw new IllegalArgumentException("a read answers about an offer that is absent");
            }
            if (reads.put(read.offerId(), read) != null) {
                throw new IllegalArgumentException("a read answers twice about " + read.offerId());
            }
        }
        return reads;
    }
}
