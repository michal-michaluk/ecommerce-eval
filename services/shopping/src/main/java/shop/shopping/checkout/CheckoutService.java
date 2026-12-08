package shop.shopping.checkout;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

import shop.shopping.delivery.DeliveryChoice;
import shop.shopping.delivery.MethodRequest;
import shop.shopping.delivery.MethodVerdict;
import shop.shopping.handover.CheckoutHandover;
import shop.shopping.handover.CheckoutHandovers;
import shop.shopping.handover.Handover;
import shop.shopping.error.ShoppingException;

@Service
class CheckoutService implements CheckoutHandovers {

    private static final String CHECKOUT_PREFIX = "CO-";

    private final CheckoutProcessRepository checkouts;

    private final DeliveryMethods deliveryMethods;

    private final DeliveryMethodsPolicy policies;

    CheckoutService(CheckoutProcessRepository checkouts, DeliveryMethods deliveryMethods, DeliveryMethodsPolicy policies) {
        this.checkouts = checkouts;
        this.deliveryMethods = deliveryMethods;
        this.policies = policies;
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public CheckoutHandover accept(Handover handover) {
        return accepted(handover);
    }

    private CheckoutHandover accepted(Handover handover) {
        return checkouts.get(handover.basketId())
                .map(held -> acceptedBy(held, handover))
                .orElseGet(() -> openedOrTheWinnerOfARace(handover));
    }

    private CheckoutHandover acceptedBy(CheckoutProcessEditor held, Handover handover) {
        CheckoutProcess current = held.toSnapshot();
        ensureTheOrderIsNotFrozen(current);
        ensureNotOlderThanTheHeldRevision(current, handover);
        if (current.contentDigest().equals(handover.contentDigest())) {
            return receiptOf(current);
        }
        held.reprice(handover, deliveryHolds(current.delivery(), handover));
        checkouts.save(held);
        return receiptOf(held.toSnapshot());
    }

    private CheckoutHandover openedOrTheWinnerOfARace(Handover handover) {
        try {
            return stored(CheckoutProcessEditor.open(handover, mintedCheckoutId()));
        } catch (DataIntegrityViolationException contended) {
            return accepted(handover);
        }
    }

    private CheckoutHandover stored(CheckoutProcessEditor opened) {
        checkouts.save(opened);
        return receiptOf(opened.toSnapshot());
    }

    private static void ensureTheOrderIsNotFrozen(CheckoutProcess held) {
        if (held.state() != CheckoutState.open) {
            throw new ShoppingException(ShoppingException.Error.CHECKOUT_FROZEN, held.basketId(), held.checkoutId(),
                    held.state());
        }
    }

    private static void ensureNotOlderThanTheHeldRevision(CheckoutProcess held, Handover handover) {
        if (handover.revision() < held.revision()) {
            throw new ShoppingException(ShoppingException.Error.HANDOVER_STALE, handover.basketId(), handover.revision(),
                    held.revision());
        }
    }

    private static CheckoutHandover receiptOf(CheckoutProcess held) {
        return new CheckoutHandover(held.handover().handoverId(), held.revision(), held.checkoutId());
    }

    private boolean deliveryHolds(DeliveryChoice choice, Handover newer) {
        if (choice == null) {
            return true;
        }
        return policies.decide(MethodRequest.of(deliveryMethods.methods(), newer, Optional.of(MethodRequest.Requested.of(choice))))
                .rows().stream()
                .filter(row -> row.methodCode().equals(choice.methodCode()))
                .anyMatch(MethodVerdict::feasible);
    }

    private static String mintedCheckoutId() {
        return CHECKOUT_PREFIX + UUID.randomUUID().toString().substring(0, 8);
    }
}
