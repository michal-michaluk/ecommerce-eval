package shop.shopping.basket;

import java.time.Instant;
import java.util.Objects;

import shop.shopping.offer.Availability;
import shop.shopping.offer.LastKnown;
import shop.shopping.money.Money;
import shop.shopping.error.ShoppingException;

record BasketItem(
        String offerId,
        String seller,
        int quantity,
        boolean selected,
        Availability availability,
        LastKnown lastKnown,
        Instant readAt) {

    BasketItem {
        Objects.requireNonNull(offerId, "offerId");
        Objects.requireNonNull(seller, "seller");
        Objects.requireNonNull(availability, "availability");
        Objects.requireNonNull(lastKnown, "lastKnown");
        readAt = readAt == null ? Instant.EPOCH : readAt;
        if (quantity < 1) {
            throw new ShoppingException(ShoppingException.Error.QUANTITY_NOT_POSITIVE, quantity);
        }
    }

    String currency() {
        return lastKnown.currentPrice().currency();
    }

    boolean counted() {
        return selected && availability.status() != Availability.Status.unavailable;
    }

    BasketItem merging(int more) {
        return withQuantity(grownBy(more)).withSelection(true);
    }

    BasketItem withQuantity(int quantity) {
        return new BasketItem(offerId, seller, quantity, selected, availability, lastKnown, readAt);
    }

    BasketItem withSelection(boolean selected) {
        return new BasketItem(offerId, seller, quantity, selected, availability, lastKnown, readAt);
    }

    BasketItem applying(OfferObservationCommand command) {
        Objects.requireNonNull(command, "command");
        return command.readAt().isBefore(readAt) ? this : observedAs(command);
    }

    boolean saysTheSameAs(BasketItem other) {
        Objects.requireNonNull(other, "other");
        return offerId.equals(other.offerId) && seller.equals(other.seller) && quantity == other.quantity
                && selected == other.selected && availability.equals(other.availability)
                && lastKnown.equals(other.lastKnown);
    }

    private BasketItem observedAs(OfferObservationCommand command) {
        return switch (command) {
            case OfferObservationCommand.Answered answered -> observedAs(answered);
            case OfferObservationCommand.Unanswered unanswered -> refreshed(lastKnown,
                    OfferAvailabilityDecision.decide(unanswered.observation()), seller, unanswered.readAt());
            case OfferObservationCommand.Refreshed repriced -> refreshed(repriced.snapshot().filledWith(lastKnown),
                    availability, seller, repriced.readAt());
        };
    }

    private BasketItem observedAs(OfferObservationCommand.Answered answered) {
        Availability decided = OfferAvailabilityDecision.decide(answered.observation());
        return answered.snapshot().pricedInAnotherCurrencyThan(lastKnown)
                ? refreshed(lastKnown, pricedAsLastKnown(decided), answered.seller(), answered.readAt())
                : refreshed(answered.snapshot().filledWith(lastKnown), decided, answered.seller(), answered.readAt());
    }

    private static Availability pricedAsLastKnown(Availability decided) {
        return new Availability(decided.status(), decided.reason(), true);
    }

    private BasketItem refreshed(LastKnown snapshot, Availability decided, String groupedUnder, Instant obtainedAt) {
        return new BasketItem(offerId, groupedUnder, quantity, selected, decided, snapshot, obtainedAt);
    }

    private int grownBy(int more) {
        try {
            return Math.addExact(quantity, more);
        } catch (ArithmeticException beyondTheRange) {
            throw new ShoppingException(ShoppingException.Error.QUANTITY_OUT_OF_RANGE, beyondTheRange, quantity, more);
        }
    }
}
