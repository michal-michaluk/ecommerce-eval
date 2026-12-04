package shop.shopping.checkout;

import java.time.Instant;
import java.util.Objects;

import shop.shopping.customer.Recipient;
import shop.shopping.delivery.DeliveryChoice;
import shop.shopping.handover.Handover;
import shop.shopping.money.Money;

record CheckoutProcess(
        String checkoutId,
        Handover handover,
        CheckoutState state,
        long revision,
        String contentDigest,
        DeliveryChoice delivery,
        Recipient recipient,
        String orderBody,
        String orderHash,
        Instant placedAt,
        Money paidTotal,
        String processingId,
        String fulfilmentState) {

    CheckoutProcess {
        Objects.requireNonNull(checkoutId, "checkoutId");
        Objects.requireNonNull(handover, "handover");
        Objects.requireNonNull(state, "state");
        Objects.requireNonNull(contentDigest, "contentDigest");
    }

    String basketId() {
        return handover.basketId();
    }

    String customerId() {
        return handover.customerId();
    }

    String currency() {
        return handover.currency();
    }
}
