package shop.fulfillment.processing;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import shop.fulfillment.kernel.FulfillmentException;

@Service
@Transactional
class AssignmentService {

    private final OrderProcessingRepository processings;
    private final WarehouseReservationsIntegration reservations;

    AssignmentService(OrderProcessingRepository processings, WarehouseReservationsIntegration reservations) {
        this.processings = processings;
        this.reservations = reservations;
    }

    OrderClaim claim(String processingId, String employeeId) {
        OrderFulfillmentProcess processing = claimedProcessing(processingId);
        OrderProcessing before = processing.toSnapshot();
        AssignmentGuard.Verdict verdict = AssignmentGuard.decide(before.state(), before.assignee(), employeeId);
        OrderProcessing claimed = claimAndReserve(processing, employeeId, verdict);
        return new OrderClaim(claimed, verdict instanceof AssignmentGuard.Verdict.Grant);
    }

    private OrderFulfillmentProcess claimedProcessing(String processingId) {
        return processings.get(processingId)
                .orElseThrow(() -> new FulfillmentException(
                        FulfillmentException.Error.PROCESSING_NOT_FOUND, processingId));
    }

    private OrderProcessing claimAndReserve(OrderFulfillmentProcess processing, String employeeId,
                                            AssignmentGuard.Verdict verdict) {
        processing.assignTo(employeeId);
        processings.save(processing);
        OrderProcessing claimed = processing.toSnapshot();
        reserveWhenGranted(verdict, claimed);
        return claimed;
    }

    private void reserveWhenGranted(AssignmentGuard.Verdict verdict, OrderProcessing claimed) {
        if (verdict instanceof AssignmentGuard.Verdict.Grant) {
            reservations.reserveClaim(claimed);
        }
    }
}
