package shop.shopping.offer;

import java.time.Instant;
import java.util.Objects;

public record OfferObservation(String offerId, OfferState offerState, Stock stock, Instant readAt) {

    public enum OfferState {
        onSale,
        removed,
        notRead
    }

    public sealed interface Stock permits Stock.Quantity, Stock.NotRead {

        record Quantity(int units) implements Stock {

            public boolean someLeft() {
                return units > 0;
            }
        }

        enum NotRead implements Stock {
            notRead
        }
    }

    public OfferObservation {
        Objects.requireNonNull(offerId, "offerId");
        Objects.requireNonNull(offerState, "offerState");
        Objects.requireNonNull(stock, "stock");
        Objects.requireNonNull(readAt, "readAt");
    }
}
