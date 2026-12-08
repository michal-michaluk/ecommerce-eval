package shop.fulfillment.processing;

import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import shop.fulfillment.kernel.FulfillmentException;
import shop.fulfillment.kernel.OrderPosition;
import shop.fulfillment.kernel.PositionState;
import shop.fulfillment.kernel.ProductId;
import shop.fulfillment.kernel.StockAtLocation;
import shop.fulfillment.kernel.WarehouseStock;

@Component
@Transactional
class PickListProjection {

    static final String ORDER_KEY = "fulfillment.picklist.order";
    static final String SPLIT_KEY = "fulfillment.picklist.split";

    private final OrderProcessingRepository processings;
    private final Optional<WarehouseStock> warehouse;
    private final Clock clock;
    private final PickListCalculation calculation;

    PickListProjection(OrderProcessingRepository processings, Optional<WarehouseStock> warehouse, Clock clock,
                       Environment configuration) {
        this.processings = processings;
        this.warehouse = warehouse;
        this.clock = clock;
        this.calculation = configuredCalculation(configuration);
    }

    @Transactional(readOnly = true)
    public PickList findPickList(String processingId) {
        return findPickList(processings.get(processingId)
                .map(OrderFulfillmentProcess::toSnapshot)
                .orElseThrow(() -> new FulfillmentException(
                        FulfillmentException.Error.PROCESSING_NOT_FOUND, processingId)));
    }

    PickList findPickList(OrderProcessing processing) {
        return calculation.calculate(processing, stockAt(processing), Instant.now(clock));
    }

    private Map<ProductId, List<StockAtLocation>> stockAt(OrderProcessing processing) {
        Map<ProductId, List<StockAtLocation>> observations = new LinkedHashMap<>();
        processing.positions().stream()
                .filter(position -> position.state() == PositionState.PENDING)
                .map(OrderPosition::productNumber)
                .map(ProductId::new)
                .distinct()
                .forEach(product -> observations.put(product, answeringWarehouse().stockAt(product)));
        return observations;
    }

    private static PickListCalculation configuredCalculation(Environment configuration) {
        return new PickListCalculation(
                orderOf(configuration.getProperty(ORDER_KEY)),
                splitOf(configuration.getProperty(SPLIT_KEY)));
    }

    private static PickListCalculation.PickListOrder orderOf(String configured) {
        return "scarcity-first".equals(configured)
                ? PickListCalculation.PickListOrder.SCARCITY_FIRST
                : PickListCalculation.PickListOrder.LOCATION_CODE;
    }

    private static PickListCalculation.PickListSplit splitOf(String configured) {
        return "single-location".equals(configured)
                ? PickListCalculation.PickListSplit.SINGLE_LOCATION
                : PickListCalculation.PickListSplit.MULTI_LOCATION;
    }

    private WarehouseStock answeringWarehouse() {
        return warehouse.orElseThrow(() -> new FulfillmentException(
                FulfillmentException.Error.WAREHOUSE_NOT_WIRED, "reading the pick list"));
    }
}
