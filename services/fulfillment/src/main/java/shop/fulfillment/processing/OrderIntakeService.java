package shop.fulfillment.processing;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import shop.fulfillment.kernel.FulfillmentException;
import shop.fulfillment.kernel.Order;

@Service
@Transactional
class OrderIntakeService {

    private final OrderProcessingRepository processings;

    OrderIntakeService(OrderProcessingRepository processings) {
        this.processings = processings;
    }

    OrderAcceptance accept(OrderHandover handover) {
        Order order = handover.toOrder();
        return processings.findByOrderHash(order.orderHash())
                .map(processing -> duplicate(processing, order))
                .orElseGet(() -> new OrderAcceptance(startProcessing(order), false));
    }

    private static OrderAcceptance duplicate(OrderFulfillmentProcess processing, Order order) {
        OrderProcessing started = processing.toSnapshot();
        if (!started.order().canonicalDigest().equals(order.canonicalDigest())) {
            throw new FulfillmentException(FulfillmentException.Error.ORDER_HASH_CONFLICT, order.orderHash());
        }
        return new OrderAcceptance(started, true);
    }

    private OrderProcessing startProcessing(Order order) {
        OrderFulfillmentProcess processing = OrderFulfillmentProcess.startProcessing(processings.nextIdentity(), order);
        processings.save(processing);
        return processing.toSnapshot();
    }
}
