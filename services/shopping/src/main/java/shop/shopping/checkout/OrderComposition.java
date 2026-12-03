package shop.shopping.checkout;

import java.time.Instant;
import java.util.List;

import shop.shopping.customer.Address;
import shop.shopping.customer.Recipient;
import shop.shopping.delivery.DeliveryChoice;
import shop.shopping.error.ShoppingException;
import shop.shopping.order.Order;
import shop.shopping.order.OrderDelivery;
import shop.shopping.order.OrderInvoicing;
import shop.shopping.order.OrderLine;
import shop.shopping.order.OrderLocation;
import shop.shopping.order.OrderPayment;
import shop.shopping.payment.PaymentConfirmation;

/**
 * Element 06 §Behaviour: the composition of the frozen checkout's own accepted content into the {@link Order} — a pure function of
 * what the checkout already holds, called once per confirm after the guard (element 10) and the payment confirmation (element 07)
 * passed (element 03 RULE-9, element 11 §4 step 6).
 *
 * <p>It reads the checkout and never the handover: the lines come from the {@link Repricing} — the per-row answer that already
 * replaced the handover's prices with the offer read's {@code productNumber} and {@code name} (element 08 B-1, D39) — the delivery
 * from the choice, the payment method from the confirmation and the invoicing from the recipient (element 06 §Field mapping,
 * element 05 §Mapping). Composing from the handover instead would let a price-bearing snapshot decide what is bought, and would
 * have no product number to name a line with.
 *
 * <p><strong>Nothing money leaves.</strong> The choice's price, the repricing's totals and differences and the confirmation's amount
 * are all read by the checkout and none is passed on: the order carries no money (RULE-5), no seller (RULE-12) and no checkout or
 * basket identity, because no such value is ever constructed here.
 *
 * <p><strong>A refusal here is our defect.</strong> All seven preconditions — at least one line, one line per product number, a
 * quantity of at least one, non-blank identifiers, one location consistent with its kind, a non-blank method code and a non-blank
 * buyer name with a complete address — are refused with {@link ShoppingException.Error#ORDER_INCOMPLETE} or
 * {@link ShoppingException.Error#ORDER_LINE_DUPLICATE}, both of which have no client answer: element 10 and the confirmation refuse
 * such a checkout before an order exists, so a reached refusal is never the customer's to repair (element 06 §Failure outcomes).
 * The refusal values live in the types themselves; this class only maps, so each rule is stated once.
 */
final class OrderComposition {

    private OrderComposition() {
    }

    /**
     * Composes the order the checkout is handed over as.
     *
     * @param frozen   the checkout at its freeze point — its delivery choice and its recipient are the order's own source
     * @param repricing the re-priced content, whose lines carry the product number, the name and the quantity (element 08)
     * @param payment  the confirmation, from which only {@code method} crosses (D22)
     * @param placedAt the instant the guarded action passed, minted with the hash and reused by every retry (RULE-11)
     * @return the document with its content identity
     */
    static Order compose(CheckoutProcess frozen, Repricing repricing, PaymentConfirmation payment, Instant placedAt) {
        return Order.minted(placedAt, linesOf(repricing), deliveryOf(frozen), paymentOf(payment), invoicingOf(frozen));
    }

    private static List<OrderLine> linesOf(Repricing repricing) {
        return repricing.lines().stream()
                .map(line -> new OrderLine(line.productNumber(), line.name(), line.quantity()))
                .toList();
    }

    private static OrderDelivery deliveryOf(CheckoutProcess frozen) {
        if (frozen.delivery() == null) {
            throw new ShoppingException(ShoppingException.Error.ORDER_INCOMPLETE, "delivery");
        }
        DeliveryChoice choice = frozen.delivery();
        return new OrderDelivery(choice.methodCode(), locationOf(choice, frozen.recipient()));
    }

    private static OrderLocation locationOf(DeliveryChoice choice, Recipient recipient) {
        return choice.goesToAPoint()
                ? new OrderLocation(OrderLocation.Kind.PICKUP_POINT, choice.location().pointId(), null)
                : new OrderLocation(OrderLocation.Kind.ADDRESS, null, addressOf(recipient));
    }

    private static OrderPayment paymentOf(PaymentConfirmation payment) {
        if (payment == null) {
            throw new ShoppingException(ShoppingException.Error.ORDER_INCOMPLETE, "payment");
        }
        return new OrderPayment(payment.method());
    }

    private static OrderInvoicing invoicingOf(CheckoutProcess frozen) {
        Recipient recipient = frozen.recipient();
        if (recipient == null) {
            throw new ShoppingException(ShoppingException.Error.ORDER_INCOMPLETE, "invoicing");
        }
        Recipient.Invoicing invoicing = recipient.invoicing();
        return invoicing.isInvoiced()
                ? new OrderInvoicing(invoicing.buyerName(), invoicing.nip(), recipient.address())
                : new OrderInvoicing(recipient.name(), null, recipient.address());
    }

    private static Address addressOf(Recipient recipient) {
        if (recipient == null) {
            throw new ShoppingException(ShoppingException.Error.ORDER_INCOMPLETE, "delivery.location.address");
        }
        return recipient.address();
    }
}
