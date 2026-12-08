package shop.fulfillment.processing;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import shop.fulfillment.kernel.FulfillmentIssue;
import shop.fulfillment.kernel.Order;
import shop.fulfillment.kernel.OrderPosition;
import shop.fulfillment.kernel.OrderProcessingId;
import shop.fulfillment.kernel.ParcelId;
import shop.fulfillment.kernel.ProcessingState;
import shop.fulfillment.tools.Outbox;

@Component("processingKafkaIntegration")
@Transactional
class KafkaIntegration {

    static final String TOPIC = "fulfillment-process";

    private final Outbox outbox;

    KafkaIntegration(Outbox outbox) {
        this.outbox = outbox;
    }

    @EventListener
    public void handle(OrderProcessing snapshot) {
        outbox.append(TOPIC, snapshot.processingId().value(), ProcessingMessage.from(snapshot));
    }

    record ProcessingMessage(
            OrderProcessingId processingId,
            Order order,
            String orderHash,
            String assignee,
            ProcessingState state,
            ProcessingState heldState,
            List<OrderPosition> positions,
            ParcelId parcelId,
            List<FulfillmentIssue> issues) {

        static ProcessingMessage from(OrderProcessing snapshot) {
            return new ProcessingMessage(snapshot.processingId(), snapshot.order(), snapshot.orderHash(),
                    snapshot.assignee(), snapshot.state(), snapshot.heldState(), snapshot.positions(),
                    snapshot.parcelId(), snapshot.issues());
        }
    }
}
