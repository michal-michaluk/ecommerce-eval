package shop.shopping.checkout;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import shop.shopping.delivery.DeliveryMethod;
import shop.shopping.handover.Handover;
import shop.shopping.money.Money;
import shop.shopping.money.Totals;
import shop.shopping.offer.ItemAvailability;
import shop.shopping.offer.OfferContent;
import shop.shopping.offer.OfferUnreadable;

final class CheckoutRepricing {

    private CheckoutRepricing() {
    }

    static Repricing reprice(Handover handover, List<OfferAnswer> offerReads, DeliveryMethod chosenMethod) {
        Objects.requireNonNull(handover, "handover");
        Map<String, OfferAnswer> reads = byOffer(offerReads);
        List<RepricedLine> lines = handover.selection().stream()
                .map(line -> repricedLineOf(line, reads.get(line.offerId()), handover.currency()))
                .toList();
        Totals totals = totalsOf(handover, lines, chosenMethod);
        return new Repricing(lines, totals, differenceOf(totals, handover.totals()), blockedOf(lines));
    }

    private static RepricedLine repricedLineOf(Handover.Line line, OfferAnswer read, String currency) {
        if (read == null || read.absent()) {
            return unavailable(line, currency);
        }
        if (read.failed()) {
            return stale(line);
        }
        return lineOf(line, read.content(), currency);
    }

    private static RepricedLine lineOf(Handover.Line line, OfferContent content, String currency) {
        if (content.availability() == ItemAvailability.unavailable) {
            return unavailable(line, currency);
        }
        return isNotUsable(content, currency) ? stale(line, content) : repriced(line, content);
    }

    private static boolean isNotUsable(OfferContent content, String currency) {
        return content.price() == null
                || content.price().current() == null
                || !content.price().current().currency().equals(currency);
    }

    private static RepricedLine repriced(Handover.Line line, OfferContent content) {
        Money current = content.price().current();
        return new RepricedLine(line.offerId(), productNumberOf(content), content.identity().title(), line.seller(),
                line.quantity(), line.currentPrice(), current, noDiscount(current.currency()),
                current.times(line.quantity()), RepricedLine.State.repriced);
    }

    private static RepricedLine stale(Handover.Line line, OfferContent content) {
        return new RepricedLine(line.offerId(), productNumberOf(content), content.identity().title(), line.seller(),
                line.quantity(), line.currentPrice(), line.currentPrice(), line.discount(), line.lineTotal(),
                RepricedLine.State.stale);
    }

    private static RepricedLine stale(Handover.Line line) {
        return new RepricedLine(line.offerId(), null, null, line.seller(), line.quantity(), line.currentPrice(),
                line.currentPrice(), line.discount(), line.lineTotal(), RepricedLine.State.stale);
    }

    private static RepricedLine unavailable(Handover.Line line, String currency) {
        return new RepricedLine(line.offerId(), null, null, line.seller(), line.quantity(),
                line.currentPrice(), line.currentPrice(), line.discount(), Money.zero(currency),
                RepricedLine.State.unavailable);
    }

    private static String productNumberOf(OfferContent content) {
        String stated = content.identity().productNumber();
        return stated != null ? stated : content.identity().offerNumber();
    }

    private static Money noDiscount(String currency) {
        return Money.zero(currency, Money.Kind.discount);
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

    private static Map<String, OfferAnswer> byOffer(List<OfferAnswer> offerReads) {
        Map<String, OfferAnswer> reads = new LinkedHashMap<>();
        for (OfferAnswer read : Objects.requireNonNull(offerReads, "offerReads")) {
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
