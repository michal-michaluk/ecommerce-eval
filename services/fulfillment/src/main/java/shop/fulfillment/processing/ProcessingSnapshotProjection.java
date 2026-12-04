package shop.fulfillment.processing;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import shop.fulfillment.kernel.FulfillmentException;
import shop.fulfillment.kernel.Parcels;

@Component
@Transactional
class ProcessingSnapshotProjection {

    private final OrderProcessingRepository processings;
    private final Parcels parcels;

    ProcessingSnapshotProjection(OrderProcessingRepository processings, Parcels parcels) {
        this.processings = processings;
        this.parcels = parcels;
    }

    @Transactional(readOnly = true)
    public ProcessingSnapshot findProcessing(String processingId) {
        return processings.get(processingId)
                .map(OrderFulfillmentProcess::toSnapshot)
                .map(this::rendered)
                .orElseThrow(() -> new FulfillmentException(
                        FulfillmentException.Error.PROCESSING_NOT_FOUND, processingId));
    }

    private ProcessingSnapshot rendered(OrderProcessing processing) {
        return ProcessingSnapshot.of(processing, parcels.registeredFor(processing.processingId()));
    }
}
