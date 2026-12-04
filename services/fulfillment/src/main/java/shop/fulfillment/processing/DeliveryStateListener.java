package shop.fulfillment.processing;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import shop.fulfillment.kernel.DomainEvent;

@Component
@Transactional
class DeliveryStateListener {

    private final OrderProcessingRepository processings;

    DeliveryStateListener(OrderProcessingRepository processings) {
        this.processings = processings;
    }

    @EventListener
    public void handle(DomainEvent.DeliveryStateNotified notified) {
        processings.findByParcelId(notified.parcelId())
                .ifPresent(processing -> delivered(processing, notified));
    }

    private void delivered(OrderFulfillmentProcess processing, DomainEvent.DeliveryStateNotified notified) {
        processing.applyDeliveryState(notified.leg());
        if (!processing.events.isEmpty()) {
            processings.save(processing);
        }
    }
}
