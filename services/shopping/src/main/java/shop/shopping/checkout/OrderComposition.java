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

final class OrderComposition {

    private OrderComposition() {
    }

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
