package shop.shopping.basket;

import lombok.AllArgsConstructor;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Predicate;

import shop.shopping.customer.CustomerId;
import shop.shopping.offer.Availability;
import shop.shopping.handover.Handover;
import shop.shopping.handover.HandoverDraft;
import shop.shopping.handover.HandoverRefusal;
import shop.shopping.handover.LastHandover;
import shop.shopping.money.Money;
import shop.shopping.error.ShoppingException;
import shop.shopping.money.Totals;

@AllArgsConstructor
class BasketEditor {

    final BasketId basketId;

    final List<DomainEvent> events;

    private final CustomerId customerId;
    private final String currency;
    private List<BasketItem> items;
    private BasketState state;
    private long revision;
    private LastHandover lastHandover;

    static BasketEditor openBasketFor(BasketId basketId, CustomerId customerId, String currency) {
        Objects.requireNonNull(basketId, "basketId");
        Objects.requireNonNull(customerId, "customerId");
        return new BasketEditor(basketId, new ArrayList<>(), customerId, Money.zero(currency).currency(),
                new ArrayList<>(), BasketState.active, 0, null);
    }

    void addToBasket(BasketItem item) {
        Objects.requireNonNull(item, "item");
        ensureBasketIsActive();
        ensurePricesAreInTheBasketCurrency(item);
        BasketItem added = storeOrMerge(item);
        revision++;
        events.add(new DomainEvent.AddedToBasket(basketId, added.offerId(), added.quantity()));
    }

    void changeQuantity(String offerId, int quantity) {
        Objects.requireNonNull(offerId, "offerId");
        ensureBasketIsActive();
        ensureQuantityIsAtLeastOne(quantity);
        BasketItem stored = storedItemOrRefuse(offerId);
        ensureQuantityCanChange(stored);
        replaceQuantity(stored, quantity);
    }

    void removeItem(String offerId) {
        Objects.requireNonNull(offerId, "offerId");
        ensureBasketIsActive();
        storedItemOrRefuse(offerId);
        removeMatching(item -> item.offerId().equals(offerId));
    }

    void removeSelectedItems() {
        ensureBasketIsActive();
        removeMatching(BasketItem::selected);
    }

    void removeEverything() {
        ensureBasketIsActive();
        removeMatching(item -> true);
    }

    void select(BasketSelection selection, boolean selected) {
        Objects.requireNonNull(selection, "selection");
        ensureBasketIsActive();
        ensureTheNamedOfferIsInTheBasket(selection);
        long uncovered = items.stream().filter(item -> selection.covers(item) && item.selected() != selected).count();
        if (uncovered > 0) {
            items.replaceAll(item -> selection.covers(item) ? item.withSelection(selected) : item);
            revision++;
        }
    }

    HandoverDraft handOver(Instant now, Totals totals) {
        Objects.requireNonNull(now, "now");
        Objects.requireNonNull(totals, "totals");
        ensureBasketIsActive();
        ensureSelectionCanCross();
        return draftOf(handoverLines(), totals, now);
    }

    private HandoverDraft draftOf(List<Handover.Line> selection, Totals totals, Instant now) {
        String digest = Handover.contentDigestOf(basketId.value(), customerId.value(), selection, totals);
        boolean repeated = isAlreadyRecorded(digest);
        return new HandoverDraft(selection, repeated ? lastHandover : recordHandover(digest, now), repeated);
    }

    boolean applyObservation(OfferObservationCommand command) {
        Objects.requireNonNull(command, "command");
        if (state != BasketState.active) {
            return false;
        }
        return storedItem(command.offerId())
                .map(item -> replaceIfObservedAs(item, command))
                .orElse(false);
    }

    boolean archive() {
        if (state != BasketState.active) {
            return false;
        }
        state = BasketState.archived;
        return true;
    }

    Basket toSnapshot() {
        return new Basket(basketId, customerId, currency, state, List.copyOf(items), revision, lastHandover);
    }

    private BasketItem storeOrMerge(BasketItem item) {
        Optional<BasketItem> stored = storedItem(item.offerId());
        BasketItem added = stored.map(existing -> existing.merging(item.quantity()))
                .orElseGet(() -> item.withSelection(true));
        stored.ifPresentOrElse(existing -> items.set(items.indexOf(existing), added), () -> items.add(added));
        return added;
    }

    private boolean replaceIfObservedAs(BasketItem stored, OfferObservationCommand command) {
        BasketItem refreshed = stored.applying(command);
        if (refreshed.saysTheSameAs(stored)) {
            return rememberRead(refreshed, stored);
        }
        items.set(items.indexOf(stored), refreshed);
        revision++;
        return true;
    }

    private boolean rememberRead(BasketItem refreshed, BasketItem stored) {
        if (refreshed.equals(stored)) {
            return false;
        }
        items.set(items.indexOf(stored), refreshed);
        return true;
    }

    private void replaceQuantity(BasketItem stored, int quantity) {
        if (stored.quantity() != quantity) {
            items.set(items.indexOf(stored), stored.withQuantity(quantity));
            revision++;
            events.add(new DomainEvent.BasketQuantityChanged(
                    basketId, stored.offerId(), stored.quantity(), quantity));
        }
    }

    private void removeMatching(Predicate<BasketItem> scope) {
        List<BasketItem> removed = items.stream().filter(scope).toList();
        if (!removed.isEmpty()) {
            items.removeAll(removed);
            removed.forEach(item -> events.add(new DomainEvent.RemovedFromBasket(basketId, item.offerId())));
            revision++;
        }
    }

    private List<Handover.Line> handoverLines() {
        return selectedItems().stream().map(BasketEditor::lineOf).toList();
    }

    private static Handover.Line lineOf(BasketItem item) {
        Money currentPrice = item.lastKnown().currentPrice();
        return new Handover.Line(item.offerId(), item.seller(), item.quantity(), item.availability(),
                currentPrice, item.lastKnown().discount(), currentPrice.times(item.quantity()));
    }

    private LastHandover recordHandover(String digest, Instant now) {
        revision++;
        lastHandover = new LastHandover(revision, digest, basketId.value(), now);
        events.add(new DomainEvent.GoToCheckout(basketId, selectedOfferIds()));
        return lastHandover;
    }

    private boolean isAlreadyRecorded(String digest) {
        return lastHandover != null && lastHandover.contentDigest().equals(digest);
    }

    private List<BasketItem> selectedItems() {
        return items.stream().filter(BasketItem::selected).toList();
    }

    private List<String> selectedOfferIds() {
        return selectedItems().stream().map(BasketItem::offerId).toList();
    }

    private Optional<BasketItem> storedItem(String offerId) {
        return items.stream().filter(item -> item.offerId().equals(offerId)).findFirst();
    }

    private BasketItem storedItemOrRefuse(String offerId) {
        return storedItem(offerId).orElseThrow(
                () -> new ShoppingException(ShoppingException.Error.OFFER_NOT_FOUND, offerId));
    }

    private void ensureBasketIsActive() {
        if (state != BasketState.active) {
            throw new ShoppingException(ShoppingException.Error.BASKET_INACTIVE, basketId.value(), state);
        }
    }

    private void ensurePricesAreInTheBasketCurrency(BasketItem item) {
        if (!currency.equals(item.currency())) {
            throw new ShoppingException(ShoppingException.Error.CURRENCY_MISMATCH, item.currency(), currency);
        }
    }

    private void ensureQuantityIsAtLeastOne(int quantity) {
        if (quantity < 1) {
            throw new ShoppingException(ShoppingException.Error.QUANTITY_NOT_POSITIVE, quantity);
        }
    }

    private void ensureQuantityCanChange(BasketItem item) {
        if (item.availability().status() == Availability.Status.unavailable) {
            throw new ShoppingException(ShoppingException.Error.OFFER_UNAVAILABLE, item.offerId());
        }
    }

    private void ensureTheNamedOfferIsInTheBasket(BasketSelection selection) {
        if (selection instanceof BasketSelection.Item named && items.stream().noneMatch(selection::covers)) {
            throw new ShoppingException(ShoppingException.Error.OFFER_NOT_FOUND, named.offerId());
        }
    }

    private void ensureSelectionCanCross() {
        List<BasketItem> selected = selectedItems();
        if (selected.isEmpty()) {
            throw new ShoppingException(ShoppingException.Error.NOTHING_SELECTED, basketId.value());
        }
        List<HandoverRefusal> blocked = selected.stream()
                .filter(item -> item.availability().blocksHandover())
                .map(item -> HandoverRefusal.of(item.offerId(), item.availability()))
                .toList();
        if (!blocked.isEmpty()) {
            throw new ShoppingException(ShoppingException.Error.BLOCKED_BY_ITEMS, basketId.value(), blocked);
        }
    }
}
