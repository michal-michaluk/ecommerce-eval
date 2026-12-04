package shop.shopping.handover;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

import shop.shopping.error.ShoppingException;
import shop.shopping.money.Money;
import shop.shopping.money.Totals;
import shop.shopping.offer.Availability;

public record Handover(
        String handoverId,
        String basketId,
        String customerId,
        String currency,
        long revision,
        Instant createdAt,
        String contentDigest,
        List<Line> selection,
        Totals totals,
        List<ShipmentEstimate> deliveryEstimates) {

    private static final String CANONICAL_FORM = "basket-handover-v3";

    private static final String DIGEST_ALGORITHM = "SHA-256";

    private static final String DIGEST_PREFIX = "sha256:";

    private static final String ABSENT = "-";

    public record Line(
            String offerId,
            String seller,
            int quantity,
            Availability availability,
            Money currentPrice,
            Money discount,
            Money lineTotal) {

        public Line {
            Objects.requireNonNull(offerId, "offerId");
            Objects.requireNonNull(seller, "seller");
            Objects.requireNonNull(availability, "availability");
            Objects.requireNonNull(currentPrice, "currentPrice");
            Objects.requireNonNull(discount, "discount");
            Objects.requireNonNull(lineTotal, "lineTotal");
        }
    }

    public Handover {
        Objects.requireNonNull(handoverId, "handoverId");
        Objects.requireNonNull(basketId, "basketId");
        Objects.requireNonNull(customerId, "customerId");
        Objects.requireNonNull(currency, "currency");
        Objects.requireNonNull(createdAt, "createdAt");
        Objects.requireNonNull(contentDigest, "contentDigest");
        Objects.requireNonNull(totals, "totals");
        deliveryEstimates = deliveryEstimates == null ? List.of() : List.copyOf(deliveryEstimates);
        selection = List.copyOf(selection);
        ensureDigestIdentifiesTheContent(basketId, customerId, contentDigest, selection, totals);
    }

    public static String contentDigestOf(String basketId, String customerId, List<Line> selection, Totals totals) {
        try {
            MessageDigest sha256 = MessageDigest.getInstance(DIGEST_ALGORITHM);
            byte[] digest = sha256.digest(
                    canonicalFormOf(basketId, customerId, selection, totals).getBytes(StandardCharsets.UTF_8));
            return DIGEST_PREFIX + HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(DIGEST_ALGORITHM + " is a digest every Java runtime carries", impossible);
        }
    }

    private static String canonicalFormOf(String basketId, String customerId, List<Line> selection, Totals totals) {
        StringBuilder canonical = new StringBuilder(record("form", CANONICAL_FORM));
        canonical.append(record("basket", basketId));
        canonical.append(record("customer", customerId));
        selection.stream().sorted(Handover::byOffer).forEach(line -> canonical.append(canonicalLine(line)));
        canonical.append(canonicalTotals(totals));
        return canonical.toString();
    }

    private static int byOffer(Line line, Line other) {
        return line.offerId().compareTo(other.offerId());
    }

    private static String canonicalLine(Line line) {
        return record("line", line.offerId(), line.seller(), Integer.toString(line.quantity()),
                line.availability().status().name(), line.availability().reason().name(),
                Boolean.toString(line.availability().stale()))
                + record("currentPrice", amountOf(line.currentPrice()))
                + record("discount", amountOf(line.discount()))
                + record("lineTotal", amountOf(line.lineTotal()));
    }

    private static String canonicalTotals(Totals totals) {
        return record("productValue", amountOf(totals.productValue()))
                + record("discountValue", amountOf(totals.discountValue()))
                + record("delivery", amountOf(totals.delivery()))
                + record("totalWithDelivery", amountOf(totals.totalWithDelivery()));
    }

    private static String amountOf(Money amount) {
        return record("amount", Long.toString(amount.amount()), amount.currency(), amount.kind().name());
    }

    private static String record(String... components) {
        return String.join("", Stream.of(components)
                .map(component -> component == null ? ABSENT : component.length() + ":" + component)
                .toList());
    }

    private static void ensureDigestIdentifiesTheContent(String basketId, String customerId, String contentDigest,
            List<Line> selection, Totals totals) {
        if (!contentDigest.equals(contentDigestOf(basketId, customerId, selection, totals))) {
            throw new IllegalArgumentException(
                    "content digest " + contentDigest + " is not the digest of the payload it is carried by");
        }
    }
}
