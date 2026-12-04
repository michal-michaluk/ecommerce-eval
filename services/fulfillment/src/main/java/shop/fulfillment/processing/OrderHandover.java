package shop.fulfillment.processing;

import java.time.Instant;
import java.util.List;

import shop.fulfillment.kernel.Delivery;
import shop.fulfillment.kernel.Invoicing;
import shop.fulfillment.kernel.Order;
import shop.fulfillment.kernel.OrderLine;
import shop.fulfillment.kernel.Payment;

record OrderHandover(
        String orderHash,
        Instant placedAt,
        List<OrderLine> lines,
        Delivery delivery,
        Payment payment,
        Invoicing invoicing) {

    Order toOrder() {
        return Order.builder()
                .orderHash(orderHash)
                .placedAt(placedAt)
                .lines(lines)
                .delivery(delivery)
                .payment(payment)
                .invoicing(invoicing)
                .build();
    }
}
