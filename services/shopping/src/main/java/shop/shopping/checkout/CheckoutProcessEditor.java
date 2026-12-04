package shop.shopping.checkout;

import lombok.AllArgsConstructor;

import java.time.Instant;
import java.util.Objects;

import shop.shopping.customer.Recipient;
import shop.shopping.delivery.DeliveryChoice;
import shop.shopping.handover.Handover;
import shop.shopping.money.Money;
import shop.shopping.error.ShoppingException;

@AllArgsConstructor
class CheckoutProcessEditor {

    private final String checkoutId;

    private Handover handover;
    private CheckoutState state;
    private long revision;
    private String contentDigest;
    private DeliveryChoice delivery;
    private Recipient recipient;
    private String orderBody;
    private String orderHash;
    private Instant placedAt;
    private Money paidTotal;
    private String processingId;
    private String fulfilmentState;

    static CheckoutProcessEditor open(Handover handover, String checkoutId) {
        Objects.requireNonNull(handover, "handover");
        Objects.requireNonNull(checkoutId, "checkoutId");
        return new CheckoutProcessEditor(checkoutId, handover, CheckoutState.open, handover.revision(),
                handover.contentDigest(), null, null, null, null, null, null, null, null);
    }

    static CheckoutProcessEditor restore(CheckoutProcess snapshot) {
        Objects.requireNonNull(snapshot, "snapshot");
        return new CheckoutProcessEditor(snapshot.checkoutId(), snapshot.handover(), snapshot.state(),
                snapshot.revision(), snapshot.contentDigest(), snapshot.delivery(), snapshot.recipient(),
                snapshot.orderBody(), snapshot.orderHash(), snapshot.placedAt(), snapshot.paidTotal(),
                snapshot.processingId(), snapshot.fulfilmentState());
    }

    void reprice(Handover newer, boolean deliveryHolds) {
        Objects.requireNonNull(newer, "handover");
        ensureStateIs(CheckoutState.open);
        ensureNotOlderThanTheHeldRevision(newer);
        handover = newer;
        revision = newer.revision();
        contentDigest = newer.contentDigest();
        if (!deliveryHolds) {
            delivery = null;
        }
    }

    void chooseDelivery(DeliveryChoice choice) {
        Objects.requireNonNull(choice, "choice");
        ensureStateIs(CheckoutState.open);
        delivery = choice;
    }

    void saveRecipient(Recipient saved) {
        Objects.requireNonNull(saved, "recipient");
        ensureStateIs(CheckoutState.open);
        recipient = saved;
    }

    void confirm(String orderHash, String orderBody, Instant placedAt, Money paidTotal) {
        Objects.requireNonNull(orderHash, "orderHash");
        Objects.requireNonNull(orderBody, "orderBody");
        Objects.requireNonNull(placedAt, "placedAt");
        Objects.requireNonNull(paidTotal, "paidTotal");
        if (state != CheckoutState.open) {
            return;
        }
        this.orderHash = orderHash;
        this.orderBody = orderBody;
        this.placedAt = placedAt;
        this.paidTotal = paidTotal;
        state = CheckoutState.confirmed;
    }

    void markOrdered(String processingId, String fulfilmentState) {
        Objects.requireNonNull(processingId, "processingId");
        Objects.requireNonNull(fulfilmentState, "fulfilmentState");
        if (state == CheckoutState.ordered) {
            return;
        }
        ensureStateIs(CheckoutState.confirmed);
        this.processingId = processingId;
        this.fulfilmentState = fulfilmentState;
        state = CheckoutState.ordered;
    }

    void release() {
        if (state == CheckoutState.open) {
            return;
        }
        ensureStateIs(CheckoutState.confirmed);
        state = CheckoutState.open;
        orderBody = null;
        orderHash = null;
        placedAt = null;
        paidTotal = null;
    }

    CheckoutProcess toSnapshot() {
        return new CheckoutProcess(checkoutId, handover, state, revision, contentDigest, delivery, recipient,
                orderBody, orderHash, placedAt, paidTotal, processingId, fulfilmentState);
    }

    private String basketId() {
        return handover.basketId();
    }

    private void ensureStateIs(CheckoutState required) {
        if (state != required) {
            throw new ShoppingException(ShoppingException.Error.CHECKOUT_NOT_OPEN, basketId(), state);
        }
    }

    private void ensureNotOlderThanTheHeldRevision(Handover newer) {
        if (newer.revision() < revision) {
            throw new ShoppingException(ShoppingException.Error.HANDOVER_STALE, basketId(), newer.revision(), revision);
        }
    }
}
