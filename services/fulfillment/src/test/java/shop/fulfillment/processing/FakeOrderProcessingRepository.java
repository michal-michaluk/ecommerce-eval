package shop.fulfillment.processing;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import shop.fulfillment.kernel.IssueId;
import shop.fulfillment.kernel.OrderProcessingId;
import shop.fulfillment.kernel.ParcelId;

class FakeOrderProcessingRepository implements OrderProcessingRepository {

    final Map<String, OrderFulfillmentProcess> processings = new LinkedHashMap<>();
    final List<String> saved = new ArrayList<>();
    private int minted;
    private int issuesMinted;

    @Override
    public Optional<OrderFulfillmentProcess> get(String processingId) {
        return Optional.ofNullable(processings.get(processingId));
    }

    @Override
    public Optional<OrderFulfillmentProcess> findByOrderHash(String orderHash) {
        return processings.values().stream()
                .filter(processing -> orderHash.equals(processing.toSnapshot().orderHash()))
                .findFirst();
    }

    @Override
    public Optional<OrderFulfillmentProcess> findByParcelId(ParcelId parcelId) {
        return processings.values().stream()
                .filter(processing -> parcelId.equals(processing.toSnapshot().parcelId()))
                .findFirst();
    }

    @Override
    public OrderProcessingId nextIdentity() {
        return new OrderProcessingId("OP-2026-%04d".formatted(++minted));
    }

    @Override
    public IssueId nextIssueIdentity() {
        return new IssueId("ISS-2026-%04d".formatted(++issuesMinted));
    }

    @Override
    public void save(OrderFulfillmentProcess processing) {
        processings.put(processing.processingId.value(), processing);
        saved.add(processing.processingId.value());
    }

    void store(OrderFulfillmentProcess processing) {
        processings.put(processing.processingId.value(), processing);
    }

    OrderFulfillmentProcess stored(OrderProcessingId processingId) {
        return processings.get(processingId.value());
    }

    List<OrderFulfillmentProcess> all() {
        return List.copyOf(processings.values());
    }
}
