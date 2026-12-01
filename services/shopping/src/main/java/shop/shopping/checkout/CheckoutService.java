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

/**
 * The receiving end of the basket's terminal action (element 09, D32): it takes the handover, keeps what it accepted in the one
 * row a basket ever has, and answers the receipt. What the checkout slice's own process then does — the order it creates, the
 * price difference it reports, payment and delivery methods — belongs to its own specification (D4) and is not here.
 *
 * <p><strong>The row is the receipt.</strong> {@link CheckoutProcess} is the authority for everything {@code accept} answers, so
 * nothing is remembered in this process: a restart replays the same {@code checkoutId} instead of minting a second one (element
 * 15 T4, D41), a repeat of the digest already held answers the held receipt and writes nothing (T2), and one basket never holds
 * two checkouts (T1).
 *
 * <p><strong>Four answers, in this order.</strong> A checkout whose order is frozen — {@code confirmed} or {@code ordered} —
 * accepts no handover at all and is refused with {@code CHECKOUT_FROZEN} before either key is read, because the content the order
 * was composed from may not move under it (RULE-13, D29, D30, T7). A revision older than the held one is refused with
 * {@code HANDOVER_STALE} and changes nothing (RULE-3, D35, T3). The same {@code contentDigest} at a revision that check let
 * through answers the held receipt and stores nothing (RULE-4, D41, T2). Anything else is accepted — a newer revision, or the same
 * one carrying another digest, because a payload that changed after the basket failed to store the previous one is the customer's
 * edit and must not be swallowed: the payload, the revision and the digest are replaced while {@code checkoutId} stays (RULE-1,
 * D25, T5), and the recipient survives because it never came from the handover while the delivery survives only while element 09
 * still finds it feasible for the new content (RULE-7, D24).
 *
 * <p><strong>Its own transaction, replayed once.</strong> {@code accept} runs with no ambient transaction
 * ({@code Propagation.NOT_SUPPORTED}), the way {@code BasketService} creates a basket: two transactions creating the same
 * {@code basketId} produce one row and one refused insert, and a refused insert leaves the surrounding transaction unusable —
 * PostgreSQL aborts it, and the winner's row could not even be read back from it. Each repository call is therefore its own
 * transaction, the losing attempt is replayed once against the row the winner committed, and the ordinary path is answered as if
 * nothing had raced — a race is never an unmapped failure (T6). A second refusal propagates as the failure it is. The basket's
 * own write stays outside this one for the reason the port states: the basket asks before it stores, and a repeat is recognised
 * by the digest.
 *
 * <p><strong>The one framework type here is the race.</strong> The constraint violation is the adapter's to translate, the way
 * {@code DocumentBasketRepository} answers a lost creation with {@code CONCURRENT_MODIFICATION} — and this port has no error type
 * for it, so the translation stays where the node that owns the adapter can put it. Until then the catch wraps the <em>create</em>
 * only, because that is the one statement a duplicate key can refuse: a violation on any other path, and any violation the
 * replay does not answer, leaves this class as the failure it is.
 *
 * <p>It creates no order (HAND-3) and never clears or locks the basket (HAND-6): the freeze, the order, the payment confirmation
 * and the archive {@code ordered} performs are elements 06, 07, 11 and 12's own, and no path here reaches them.
 */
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

    /**
     * Opens the checkout the handover creates, and answers the winner's receipt when this insert was the losing half of a
     * first-insert race: the read above ran before the winner committed, so the row it did not see is the row the schema refuses
     * to duplicate (T6). The replay is the ordinary path and can open once more — that second refusal is the failure it is.
     */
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

    /**
     * Whether the delivery the customer chose survives the newer handover (RULE-7, D24): element 09 is asked the question it
     * answers for every choice, with the newer content and the held method and destination. A feasible verdict keeps the choice;
     * anything else — the new content making the method ineligible, or the catalogue no longer offering it at all — clears it, and
     * {@link CheckoutProcessEditor#reprice} does the clearing. A checkout holding no choice has nothing to re-validate.
     */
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
