package shop.shopping.offer;

import java.time.Instant;
import java.util.Objects;

import shop.shopping.money.Money;

public record OfferRecord(
        String offerId,
        OfferDescription description,
        OfferObservation.OfferState offerState,
        OfferObservation.Stock stock,
        Instant readAt) {

    public static final String UNKNOWN_SELLER = "unknown seller";

    public record OfferDescription(String seller, String title, String pictureUrl, Money price, Money currentPrice,
            Money discount) {

        public OfferDescription {
            ensureOneCurrency(price, currentPrice, discount);
        }

        private static void ensureOneCurrency(Money price, Money currentPrice, Money discount) {
            if (!sameCurrency(price, currentPrice) || !sameCurrency(currentPrice, discount)
                    || !sameCurrency(price, discount)) {
                throw new IllegalArgumentException("one offer is priced in one currency, got " + price + ", "
                        + currentPrice + " and " + discount);
            }
        }

        private static boolean sameCurrency(Money left, Money right) {
            return left == null || right == null || left.currency().equals(right.currency());
        }
    }

    public OfferRecord {
        Objects.requireNonNull(offerId, "offerId");
        Objects.requireNonNull(offerState, "offerState");
        Objects.requireNonNull(stock, "stock");
        Objects.requireNonNull(readAt, "readAt");
        ensureDescriptionMatchesTheAnswer(offerState, description);
    }

    public OfferObservation observation() {
        return new OfferObservation(offerId, offerState, stock, readAt);
    }

    public String sellerOrPlaceholder() {
        String seller = description == null ? null : description.seller();
        return seller == null ? UNKNOWN_SELLER + " " + offerId : seller;
    }

    private static void ensureDescriptionMatchesTheAnswer(OfferObservation.OfferState offerState,
            OfferDescription description) {
        if (offerState == OfferObservation.OfferState.notRead && description != null) {
            throw new IllegalArgumentException("a read that failed describes nothing, got " + description);
        }
    }
}
