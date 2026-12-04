package shop.shopping.basket;

import java.time.Instant;
import java.util.Objects;

import shop.shopping.money.Money;
import shop.shopping.offer.LastKnown;
import shop.shopping.offer.OfferObservation;
import shop.shopping.offer.OfferRecord;

sealed interface OfferObservationCommand
        permits OfferObservationCommand.Answered, OfferObservationCommand.Unanswered, OfferObservationCommand.Refreshed {

    static OfferObservationCommand of(OfferRecord record) {
        Objects.requireNonNull(record, "record");
        OfferRecord.OfferDescription description = record.description();
        return description == null
                ? new Unanswered(record.observation())
                : new Answered(record.observation(), OfferSnapshot.of(description), record.sellerOrPlaceholder());
    }

    static OfferObservationCommand refreshed(String offerId, Instant readAt, OfferSnapshot snapshot) {
        return new Refreshed(offerId, readAt, snapshot);
    }

    String offerId();

    Instant readAt();

    record Answered(OfferObservation observation, OfferSnapshot snapshot, String seller)
            implements OfferObservationCommand {

        public Answered {
            Objects.requireNonNull(observation, "observation");
            Objects.requireNonNull(snapshot, "snapshot");
            Objects.requireNonNull(seller, "seller");
        }

        @Override
        public String offerId() {
            return observation.offerId();
        }

        @Override
        public Instant readAt() {
            return observation.readAt();
        }
    }

    record Unanswered(OfferObservation observation) implements OfferObservationCommand {

        public Unanswered {
            Objects.requireNonNull(observation, "observation");
        }

        @Override
        public String offerId() {
            return observation.offerId();
        }

        @Override
        public Instant readAt() {
            return observation.readAt();
        }
    }

    record Refreshed(String offerId, Instant readAt, OfferSnapshot snapshot) implements OfferObservationCommand {

        public Refreshed {
            Objects.requireNonNull(offerId, "offerId");
            Objects.requireNonNull(readAt, "readAt");
            Objects.requireNonNull(snapshot, "snapshot");
        }
    }

    record OfferSnapshot(String title, String pictureUrl, Money currentPrice, Money discount) {

        static OfferSnapshot of(OfferRecord.OfferDescription description) {
            Objects.requireNonNull(description, "description");
            return new OfferSnapshot(description.title(), description.pictureUrl(), description.currentPrice(),
                    description.discount());
        }

        LastKnown filledWith(LastKnown lastKnown) {
            Objects.requireNonNull(lastKnown, "lastKnown");
            boolean keepsItsPrices = pricedInAnotherCurrencyThan(lastKnown);
            return new LastKnown(
                    title == null ? lastKnown.title() : title,
                    pictureUrl == null ? lastKnown.picture() : pictureUrl,
                    currentPrice == null || keepsItsPrices ? lastKnown.currentPrice() : asCharge(currentPrice),
                    discount == null || keepsItsPrices ? lastKnown.discount() : asDiscount(discount));
        }

        boolean pricedInAnotherCurrencyThan(LastKnown lastKnown) {
            return namesAnotherCurrency(currentPrice, lastKnown) || namesAnotherCurrency(discount, lastKnown);
        }

        private static boolean namesAnotherCurrency(Money amount, LastKnown lastKnown) {
            return amount != null && !amount.currency().equals(lastKnown.currentPrice().currency());
        }

        private static Money asCharge(Money amount) {
            return new Money(amount.amount(), amount.currency(), Money.Kind.charge);
        }

        private static Money asDiscount(Money amount) {
            return new Money(amount.amount(), amount.currency(), Money.Kind.discount);
        }
    }
}
