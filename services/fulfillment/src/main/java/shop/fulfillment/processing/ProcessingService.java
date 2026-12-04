package shop.fulfillment.processing;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;
import java.util.Optional;

import shop.fulfillment.kernel.FulfillmentException;
import shop.fulfillment.kernel.FulfillmentIssue;
import shop.fulfillment.kernel.IssueId;
import shop.fulfillment.kernel.ParcelState;
import shop.fulfillment.kernel.Parcels;
import shop.fulfillment.kernel.ProcessingState;

@Service
@Transactional
class ProcessingService {

    private final OrderProcessingRepository processings;
    private final Parcels parcels;
    private final WarehouseGoodsIssueIntegration goodsIssue;
    private final Clock clock;

    ProcessingService(OrderProcessingRepository processings, Parcels parcels,
                      WarehouseGoodsIssueIntegration goodsIssue, Clock clock) {
        this.processings = processings;
        this.parcels = parcels;
        this.goodsIssue = goodsIssue;
        this.clock = clock;
    }

    ProcessingSnapshot pick(String processingId, String productNumber, String employeeId) {
        OrderFulfillmentProcess processing = processingOf(processingId);
        boolean pickingStarts = processing.toSnapshot().state() == ProcessingState.ASSIGNED;
        processing.pick(productNumber, employeeId);
        registerParcelWhenPickingStarts(processing, pickingStarts);
        return saved(processing);
    }

    ProcessingSnapshot pack(String processingId, List<String> productNumbers, String employeeId) {
        OrderFulfillmentProcess processing = processingOf(processingId);
        productNumbers.forEach(productNumber -> processing.pack(productNumber, employeeId));
        return saved(processing);
    }

    ProcessingSnapshot markReady(String processingId) {
        OrderFulfillmentProcess processing = processingOf(processingId);
        Optional<ParcelState> parcel = parcels.registeredFor(processing.processingId);
        ReadyForDeliveryDecision.Verdict verdict = processing.markReady(parcel.map(ParcelState::parcelId).orElse(null));
        processings.save(processing);
        applyGrantedEffects(verdict, parcel, processing.toSnapshot());
        return asSnapshot(processing);
    }

    ProcessingSnapshot reportIssue(String processingId, ReportIssue command, String employeeId) {
        OrderFulfillmentProcess processing = processingOf(processingId);
        FulfillmentIssue issue = issueOf(processing, command, employeeId);
        processing.reportIssue(issue);
        return saved(processing).withIssueId(issue.issueId().value());
    }

    ProcessingSnapshot resume(String processingId, List<String> closedIssueIds) {
        OrderFulfillmentProcess processing = processingOf(processingId);
        List<IssueId> named = closedIssueIds.stream().map(IssueId::new).toList();
        List<IssueId> openBefore = openIssuesOf(processing);
        processing.resume(named, clock.instant());
        return saved(processing).withClosedIssueIds(closedBy(processing.toSnapshot(), openBefore, named));
    }

    private void applyGrantedEffects(ReadyForDeliveryDecision.Verdict verdict, Optional<ParcelState> parcel,
                                     OrderProcessing processing) {
        if (verdict instanceof ReadyForDeliveryDecision.Verdict.Grant) {
            parcel.ifPresent(registered -> parcels.requestCollection(registered.parcelId()));
            goodsIssue.issueClaim(processing);
        }
    }

    private FulfillmentIssue issueOf(OrderFulfillmentProcess processing, ReportIssue command, String employeeId) {
        return FulfillmentIssue.builder()
                .issueId(processings.nextIssueIdentity())
                .processingId(processing.processingId)
                .kind(command.kind())
                .productNumber(command.productNumber())
                .reportedBy(employeeId)
                .reportedAt(clock.instant())
                .build();
    }

    private static List<String> closedBy(OrderProcessing processing, List<IssueId> openBefore, List<IssueId> named) {
        return processing.issues().stream()
                .filter(issue -> named.contains(issue.issueId()) && openBefore.contains(issue.issueId()))
                .filter(issue -> !issue.isOpen())
                .map(issue -> issue.issueId().value())
                .toList();
    }

    private static List<IssueId> openIssuesOf(OrderFulfillmentProcess processing) {
        return processing.toSnapshot().issues().stream()
                .filter(FulfillmentIssue::isOpen)
                .map(FulfillmentIssue::issueId)
                .toList();
    }

    private void registerParcelWhenPickingStarts(OrderFulfillmentProcess processing, boolean pickingStarts) {
        if (pickingStarts) {
            OrderProcessing scanned = processing.toSnapshot();
            parcels.register(scanned.processingId(), scanned.order().delivery());
        }
    }

    private ProcessingSnapshot saved(OrderFulfillmentProcess processing) {
        processings.save(processing);
        return asSnapshot(processing);
    }

    private ProcessingSnapshot asSnapshot(OrderFulfillmentProcess processing) {
        OrderProcessing snapshot = processing.toSnapshot();
        return ProcessingSnapshot.of(snapshot, parcels.registeredFor(snapshot.processingId()));
    }

    private OrderFulfillmentProcess processingOf(String processingId) {
        return processings.get(processingId)
                .orElseThrow(() -> new FulfillmentException(
                        FulfillmentException.Error.PROCESSING_NOT_FOUND, processingId));
    }
}
