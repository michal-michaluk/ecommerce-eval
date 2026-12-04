package shop.shopping.basket;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

import shop.shopping.customer.Caller;
import shop.shopping.customer.Channel;
import shop.shopping.customer.CustomerId;
import shop.shopping.handover.CheckoutHandovers;
import shop.shopping.handover.Handover;
import shop.shopping.handover.HandoverAnswer;
import shop.shopping.handover.HandoverDraft;
import shop.shopping.handover.LastHandover;
import shop.shopping.handover.ShipmentEstimate;
import shop.shopping.error.ShoppingException;
import shop.shopping.money.Totals;
import shop.shopping.offer.LastKnown;
import shop.shopping.offer.OfferObservation;
import shop.shopping.offer.OfferRecord;

@Service
@Transactional
class BasketService {

    private final BasketRepository baskets;
    private final String currency;
    private final BasketPriceCalculation calculation;
    private final ShipmentEstimates estimates;
    private final OfferCatalog offers;
    private final CheckoutHandovers checkouts;
    private final Clock clock;

    BasketService(BasketRepository baskets, String currency, BasketPriceCalculation calculation,
            ShipmentEstimates estimates, OfferCatalog offers, CheckoutHandovers checkouts, Clock clock) {
        this.baskets = baskets;
        this.currency = currency;
        this.calculation = calculation;
        this.estimates = estimates;
        this.offers = offers;
        this.checkouts = checkouts;
        this.clock = clock;
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    Basket basketOf(CustomerId customerId) {
        Objects.requireNonNull(customerId, "customerId");
        return basketFor(customerId).toSnapshot();
    }

    @Transactional(readOnly = true)
    Basket basket(BasketId basketId) {
        return editor(basketId).toSnapshot();
    }

    BasketContent render(BasketId basketId, Caller caller, String confirmAt) {
        return answered(ownedBy(basketId, caller), caller, confirmAt);
    }

    BasketContent setQuantity(BasketId basketId, String offerId, int quantity, Caller caller, String confirmAt) {
        BasketEditor basket = ownedBy(basketId, caller);
        Basket before = basket.toSnapshot();
        putQuantity(basket, offerId, quantity);
        return answered(basket, before, caller, confirmAt);
    }

    BasketContent remove(BasketId basketId, BasketRemoval removal, String offerId, Caller caller, String confirmAt) {
        BasketEditor basket = ownedBy(basketId, caller);
        Basket before = basket.toSnapshot();
        removal.removeFrom(basket, offerId);
        return answered(basket, before, caller, confirmAt);
    }

    BasketContent updateSelection(BasketId basketId, BasketSelection selection, boolean selected, Caller caller,
            String confirmAt) {
        BasketEditor basket = ownedBy(basketId, caller);
        Basket before = basket.toSnapshot();
        basket.select(selection, selected);
        return answered(basket, before, caller, confirmAt);
    }

    Basket addToBasket(BasketId basketId, BasketItem item) {
        BasketEditor basket = editor(basketId);
        basket.addToBasket(item);
        return store(basket);
    }

    Basket changeQuantity(BasketId basketId, String offerId, int quantity) {
        BasketEditor basket = editor(basketId);
        basket.changeQuantity(offerId, quantity);
        return store(basket);
    }

    Basket applyObservation(BasketId basketId, OfferObservationCommand command) {
        BasketEditor basket = editor(basketId);
        return basket.applyObservation(command) ? store(basket) : basket.toSnapshot();
    }

    Basket removeItem(BasketId basketId, String offerId) {
        BasketEditor basket = editor(basketId);
        basket.removeItem(offerId);
        return store(basket);
    }

    Basket removeSelectedItems(BasketId basketId) {
        BasketEditor basket = editor(basketId);
        basket.removeSelectedItems();
        return store(basket);
    }

    Basket removeEverything(BasketId basketId) {
        BasketEditor basket = editor(basketId);
        basket.removeEverything();
        return store(basket);
    }

    Basket select(BasketId basketId, BasketSelection selection, boolean selected) {
        BasketEditor basket = editor(basketId);
        basket.select(selection, selected);
        return store(basket);
    }

    HandoverAnswer handOver(BasketId basketId, Caller caller) {
        BasketEditor basket = ownedBy(basketId, caller);
        observed(basket);
        Handover handover = recordedFor(basket, caller.channel());
        baskets.save(basket);
        return HandoverAnswer.of(handover);
    }

    private Handover recordedFor(BasketEditor basket, Channel channel) {
        Instant now = Instant.now(clock);
        Basket snapshot = basket.toSnapshot();
        Totals totals = calculation.calculate(snapshot, channel);
        HandoverDraft draft = basket.handOver(now, totals);
        return sentUnlessRepeated(draft, handoverOf(snapshot, draft, totals, estimates.of(snapshot.items(), null)));
    }

    private Handover sentUnlessRepeated(HandoverDraft draft, Handover handover) {
        if (!draft.repeated()) {
            checkouts.accept(handover);
        }
        return handover;
    }

    private static Handover handoverOf(Basket snapshot, HandoverDraft draft, Totals totals,
            List<ShipmentEstimate> estimates) {
        LastHandover identity = draft.identity();
        return new Handover(identity.handoverId(), snapshot.basketId().value(), snapshot.customerId().value(),
                snapshot.currency(), identity.revision(), identity.createdAt(), identity.contentDigest(),
                draft.selection(), totals, estimates);
    }

    private void observed(BasketEditor basket) {
        offers.read(basket.toSnapshot().items().stream().map(BasketItem::offerId).toList()).stream()
                .map(OfferObservationCommand::of)
                .forEach(basket::applyObservation);
    }

    private void putQuantity(BasketEditor basket, String offerId, int quantity) {
        if (holds(basket, offerId)) {
            basket.changeQuantity(offerId, quantity);
        } else {
            basket.addToBasket(offered(offerId, quantity));
        }
    }

    private BasketContent answered(BasketEditor basket, Caller caller, String confirmAt) {
        return answered(basket, basket.toSnapshot(), caller, confirmAt);
    }

    private BasketContent answered(BasketEditor basket, Basket before, Caller caller, String confirmAt) {
        observed(basket);
        Basket after = basket.toSnapshot();
        return content(after.equals(before) ? after : store(basket), caller.channel(), confirmAt);
    }

    private BasketContent content(Basket snapshot, Channel channel, String confirmAt) {
        return BasketContent.of(snapshot, calculation.calculate(snapshot, channel),
                estimates.of(snapshot.items(), confirmAt),
                calculation.delivery().rateFor(channel, snapshot.currency()));
    }

    private static boolean holds(BasketEditor basket, String offerId) {
        return basket.toSnapshot().items().stream().anyMatch(item -> item.offerId().equals(offerId));
    }

    private BasketItem offered(String offerId, int quantity) {
        return offers.read(List.of(offerId)).stream()
                .filter(record -> record.offerId().equals(offerId))
                .findFirst()
                .map(record -> rowOf(record, quantity))
                .orElseThrow(() -> new ShoppingException(ShoppingException.Error.OFFER_READ_UNAVAILABLE, offerId));
    }

    private static BasketItem rowOf(OfferRecord record, int quantity) {
        if (OfferObservationCommand.of(record) instanceof OfferObservationCommand.Answered answered) {
            return new BasketItem(answered.offerId(), answered.seller(), quantity, true,
                    OfferAvailabilityDecision.decide(answered.observation()),
                    describedBy(answered.snapshot(), record.offerId()), record.readAt());
        }
        throw record.offerState() == OfferObservation.OfferState.notRead
                ? new ShoppingException(ShoppingException.Error.OFFER_READ_UNAVAILABLE, record.offerId())
                : new ShoppingException(ShoppingException.Error.OFFER_NOT_FOUND, record.offerId());
    }

    private static LastKnown describedBy(OfferObservationCommand.OfferSnapshot snapshot, String offerId) {
        boolean describesNothing = snapshot.title() == null || snapshot.pictureUrl() == null
                || snapshot.currentPrice() == null || snapshot.discount() == null;
        if (describesNothing) {
            throw new ShoppingException(ShoppingException.Error.OFFER_READ_UNAVAILABLE, offerId);
        }
        return new LastKnown(snapshot.title(), snapshot.pictureUrl(), snapshot.currentPrice(),
                snapshot.discount());
    }

    private BasketEditor basketFor(CustomerId customerId) {
        return baskets.findActiveFor(customerId).orElseGet(() -> open(customerId));
    }

    private BasketEditor open(CustomerId customerId) {
        BasketEditor opened = BasketEditor.openBasketFor(BasketId.minted(), customerId, currency);
        try {
            baskets.save(opened);
            return opened;
        } catch (ShoppingException taken) {
            return baskets.findActiveFor(customerId).orElseThrow(() -> taken);
        }
    }

    private BasketEditor ownedBy(BasketId basketId, Caller caller) {
        Objects.requireNonNull(basketId, "basketId");
        return baskets.get(basketId.value())
                .filter(basket -> basket.toSnapshot().customerId().equals(caller.customerId()))
                .orElseThrow(() -> new ShoppingException(ShoppingException.Error.BASKET_NOT_FOUND, basketId.value()));
    }

    private BasketEditor editor(BasketId basketId) {
        Objects.requireNonNull(basketId, "basketId");
        return baskets.get(basketId.value()).orElseThrow(
                () -> new ShoppingException(ShoppingException.Error.BASKET_NOT_FOUND, basketId.value()));
    }

    private Basket store(BasketEditor basket) {
        baskets.save(basket);
        return basket.toSnapshot();
    }
}
