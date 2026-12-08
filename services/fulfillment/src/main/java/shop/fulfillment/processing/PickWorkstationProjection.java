package shop.fulfillment.processing;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import shop.fulfillment.kernel.FulfillmentException;

@Component
@Transactional
class PickWorkstationProjection {

    private final OrderProcessingRepository processings;
    private final PickListProjection pickLists;

    PickWorkstationProjection(OrderProcessingRepository processings, PickListProjection pickLists) {
        this.processings = processings;
        this.pickLists = pickLists;
    }

    @Transactional(readOnly = true)
    public PickWorkstation findWorkstation(String processingId) {
        OrderProcessing processing = processings.get(processingId)
                .map(OrderFulfillmentProcess::toSnapshot)
                .orElseThrow(() -> new FulfillmentException(
                        FulfillmentException.Error.PROCESSING_NOT_FOUND, processingId));
        return PickWorkstation.of(processing, pickLists.findPickList(processing));
    }
}
