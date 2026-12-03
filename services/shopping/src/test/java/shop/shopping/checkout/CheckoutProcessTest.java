package shop.shopping.checkout;

import org.junit.jupiter.api.Test;

import java.lang.reflect.RecordComponent;
import java.util.Arrays;

import shop.shopping.customer.Recipient;
import shop.shopping.handover.Handover;
import shop.shopping.handover.HandoverFixture;
import shop.shopping.money.MoneyFixture;
import shop.shopping.error.ShoppingException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static shop.shopping.checkout.CheckoutProcessFixture.CHECKOUT_ID;
import static shop.shopping.checkout.CheckoutProcessFixture.FULFILMENT_STATE;
import static shop.shopping.checkout.CheckoutProcessFixture.NEWER_REVISION;
import static shop.shopping.checkout.CheckoutProcessFixture.ORDER_BODY;
import static shop.shopping.checkout.CheckoutProcessFixture.ORDER_HASH;
import static shop.shopping.checkout.CheckoutProcessFixture.PLACED_AT;
import static shop.shopping.checkout.CheckoutProcessFixture.PROCESSING_ID;
import static shop.shopping.checkout.CheckoutProcessFixture.REVISION;
import static shop.shopping.checkout.CheckoutProcessFixture.aCheckout;
import static shop.shopping.checkout.CheckoutProcessFixture.aCourierChoice;
import static shop.shopping.checkout.CheckoutProcessFixture.aFilledCheckout;
import static shop.shopping.checkout.CheckoutProcessFixture.aFrozenCheckout;
import static shop.shopping.checkout.CheckoutProcessFixture.aPaidTotal;
import static shop.shopping.checkout.CheckoutProcessFixture.aPickupChoice;
import static shop.shopping.checkout.CheckoutProcessFixture.aRecipient;
import static shop.shopping.checkout.CheckoutProcessFixture.anInvoicedRecipient;
import static shop.shopping.checkout.CheckoutProcessFixture.anInvoicingThatIsNotWanted;
import static shop.shopping.checkout.CheckoutProcessFixture.anInvoicingWithoutTaxId;
import static shop.shopping.checkout.CheckoutProcessFixture.anOrderedCheckout;

/**
 * The checkout's lifecycle (element 03 RULE-1…RULE-13): the closed state set with its one back-edge, the freeze the payment
 * confirmation performs, the freeze fields a retry replays unchanged, the release that clears them and keeps the customer's data,
 * the recipient that survives a re-price and the guard verdict that is nowhere (D25, D27, D38, DoD28).
 */
class CheckoutProcessTest {

    @Test
    void opensAnOpenCheckoutHoldingTheAcceptedHandover() {
        CheckoutProcess checkout = aCheckout().toSnapshot();

        assertThat(checkout.state()).isEqualTo(CheckoutState.open);
        assertThat(checkout.checkoutId()).isEqualTo(CHECKOUT_ID);
        assertThat(checkout.basketId()).isEqualTo(HandoverFixture.BASKET_ID);
        assertThat(checkout.revision()).isEqualTo(REVISION);
        assertThat(checkout.delivery()).isNull();
        assertThat(checkout.recipient()).isNull();
        assertThat(checkout.orderHash()).isNull();
        assertThat(checkout.paidTotal()).isNull();
    }

    @Test
    void walksFromOpenToConfirmedToOrdered() {
        CheckoutProcessEditor checkout = aFilledCheckout();

        checkout.confirm(ORDER_HASH, ORDER_BODY, PLACED_AT, aPaidTotal());
        assertThat(checkout.toSnapshot().state()).isEqualTo(CheckoutState.confirmed);

        checkout.markOrdered(PROCESSING_ID, FULFILMENT_STATE);
        CheckoutProcess ordered = checkout.toSnapshot();
        assertThat(ordered.state()).isEqualTo(CheckoutState.ordered);
        assertThat(ordered.processingId()).isEqualTo(PROCESSING_ID);
        assertThat(ordered.fulfilmentState()).isEqualTo(FULFILMENT_STATE);
    }

    @Test
    void freezesTheOrderTheInstantAndTheAmountTheConfirmationAnswered() {
        CheckoutProcess frozen = aFrozenCheckout().toSnapshot();

        assertThat(frozen.orderHash()).isEqualTo(ORDER_HASH);
        assertThat(frozen.orderBody()).isEqualTo(ORDER_BODY);
        assertThat(frozen.placedAt()).isEqualTo(PLACED_AT);
        assertThat(frozen.paidTotal()).isEqualTo(aPaidTotal());
        assertThat(frozen.processingId()).isNull();
    }

    @Test
    void replaysAConfirmationWithoutDecidingTheOrderAgain() {
        CheckoutProcessEditor checkout = aFrozenCheckout();

        checkout.confirm("sha256:another", "{\"another\":true}", PLACED_AT.plusSeconds(60),
                MoneyFixture.anAmount(1));

        CheckoutProcess replayed = checkout.toSnapshot();
        assertThat(replayed.orderHash()).isEqualTo(ORDER_HASH);
        assertThat(replayed.orderBody()).isEqualTo(ORDER_BODY);
        assertThat(replayed.placedAt()).isEqualTo(PLACED_AT);
        assertThat(replayed.paidTotal()).isEqualTo(aPaidTotal());
    }

    @Test
    void keepsTheOneOrderWhenTheAcceptanceIsRepeated() {
        CheckoutProcessEditor checkout = anOrderedCheckout();

        checkout.markOrdered("OP-2026-0002", "accepted");

        assertThat(checkout.toSnapshot().processingId()).isEqualTo(PROCESSING_ID);
        assertThat(checkout.toSnapshot().state()).isEqualTo(CheckoutState.ordered);
    }

    @Test
    void releasesTheFrozenOrderAndKeepsWhatTheCustomerEntered() {
        CheckoutProcessEditor checkout = aFrozenCheckout();

        checkout.release();

        CheckoutProcess released = checkout.toSnapshot();
        assertThat(released.state()).isEqualTo(CheckoutState.open);
        assertThat(released.orderBody()).isNull();
        assertThat(released.orderHash()).isNull();
        assertThat(released.placedAt()).isNull();
        assertThat(released.paidTotal()).isNull();
        assertThat(released.delivery()).isEqualTo(aCourierChoice());
        assertThat(released.recipient()).isEqualTo(aRecipient());
    }

    @Test
    void refusesToReleaseAnOrderedCheckout() {
        CheckoutProcessEditor ordered = anOrderedCheckout();

        assertThatThrownBy(ordered::release)
                .isInstanceOfSatisfying(ShoppingException.class, refused -> assertThat(refused.error())
                        .isEqualTo(ShoppingException.Error.CHECKOUT_NOT_OPEN));
        assertThat(ordered.toSnapshot().state()).isEqualTo(CheckoutState.ordered);
        assertThat(ordered.toSnapshot().orderHash()).isEqualTo(ORDER_HASH);
    }

    @Test
    void refusesEveryDecisionOnceTheOrderIsFrozen() {
        CheckoutProcessEditor frozen = aFrozenCheckout();

        assertThatThrownBy(() -> frozen.chooseDelivery(aPickupChoice()))
                .isInstanceOfSatisfying(ShoppingException.class, refused -> assertThat(refused.error())
                        .isEqualTo(ShoppingException.Error.CHECKOUT_NOT_OPEN));
        assertThat(frozen.toSnapshot().delivery()).isEqualTo(aCourierChoice());
    }

    @Test
    void keepsTheRecipientAndTheDeliveryWhenANewerHandoverRepricesIt() {
        CheckoutProcessEditor checkout = aFilledCheckout();
        Handover newer = HandoverFixture.aHandoverOfOtherContent(NEWER_REVISION);

        checkout.reprice(newer, true);

        CheckoutProcess repriced = checkout.toSnapshot();
        assertThat(repriced.revision()).isEqualTo(NEWER_REVISION);
        assertThat(repriced.contentDigest()).isEqualTo(newer.contentDigest());
        assertThat(repriced.handover()).isEqualTo(newer);
        assertThat(repriced.recipient()).isEqualTo(aRecipient());
        assertThat(repriced.delivery()).isEqualTo(aCourierChoice());
    }

    @Test
    void clearsTheDeliveryWhenTheNewerHandoverMakesItInfeasible() {
        CheckoutProcessEditor checkout = aFilledCheckout();

        checkout.reprice(HandoverFixture.aHandoverOfOtherContent(NEWER_REVISION), false);

        assertThat(checkout.toSnapshot().delivery()).isNull();
        assertThat(checkout.toSnapshot().recipient()).isEqualTo(aRecipient());
    }

    @Test
    void refusesAHandoverOlderThanTheOneItHoldsAndKeepsTheHeldRevision() {
        CheckoutProcessEditor checkout = aCheckout();

        assertThatThrownBy(() -> checkout.reprice(HandoverFixture.aHandover(REVISION - 1), true))
                .isInstanceOfSatisfying(ShoppingException.class, refused -> assertThat(refused.error())
                        .isEqualTo(ShoppingException.Error.HANDOVER_STALE));
        assertThat(checkout.toSnapshot().revision()).isEqualTo(REVISION);
    }

    @Test
    void acceptsAnotherDigestAtTheHeldRevisionBecauseThePayloadChanged() {
        CheckoutProcessEditor checkout = aCheckout();
        Handover edited = HandoverFixture.aHandoverOfOtherContent(REVISION);

        checkout.reprice(edited, true);

        assertThat(checkout.toSnapshot().contentDigest()).isEqualTo(edited.contentDigest());
    }

    @Test
    void readsTheBasketAndTheCustomerOffTheHandoverItWasOpenedFrom() {
        CheckoutProcess checkout = aCheckout().toSnapshot();

        assertThat(checkout.customerId()).isEqualTo(HandoverFixture.CUSTOMER_ID);
        assertThat(checkout.currency()).isEqualTo(MoneyFixture.PLN);
    }

    @Test
    void dropsBothInvoiceFieldsWhenNoDocumentIsWanted() {
        Recipient.Invoicing invoicing = anInvoicingThatIsNotWanted();

        assertThat(invoicing.buyerName()).isNull();
        assertThat(invoicing.nip()).isNull();
    }

    @Test
    void refusesAnInvoicedRecipientWithoutATaxId() {
        assertThatThrownBy(CheckoutProcessFixture::anInvoicingWithoutTaxId)
                .isInstanceOfSatisfying(ShoppingException.class, refused -> assertThat(refused.error())
                        .isEqualTo(ShoppingException.Error.INVOICING_DATA_INCOMPLETE));
    }

    @Test
    void refusesAChoiceThatNamesNoDestination() {
        assertThatThrownBy(CheckoutProcessFixture::aChoiceWithoutADestination)
                .isInstanceOfSatisfying(ShoppingException.class, refused -> assertThat(refused.error())
                        .isEqualTo(ShoppingException.Error.DELIVERY_LOCATION_MISSING));
    }

    @Test
    void tellsAPickupPointFromAnAddressByTheDestinationItHolds() {
        assertThat(aPickupChoice().goesToAPoint()).isTrue();
        assertThat(aCourierChoice().goesToAPoint()).isFalse();
    }

    @Test
    void storesNoGuardVerdict() {
        assertThat(Arrays.stream(CheckoutProcess.class.getRecordComponents()).map(RecordComponent::getName))
                .noneMatch(component -> component.contains("verdict") || component.contains("guard"));
    }

    @Test
    void refusesARecipientOnAnOrderedCheckout() {
        CheckoutProcessEditor ordered = anOrderedCheckout();

        assertThatThrownBy(() -> ordered.saveRecipient(anInvoicedRecipient()))
                .isInstanceOfSatisfying(ShoppingException.class, refused -> assertThat(refused.error())
                        .isEqualTo(ShoppingException.Error.CHECKOUT_NOT_OPEN));
        assertThat(ordered.toSnapshot().recipient()).isEqualTo(aRecipient());
    }
}
