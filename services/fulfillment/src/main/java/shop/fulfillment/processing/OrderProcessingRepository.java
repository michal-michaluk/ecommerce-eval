package shop.fulfillment.processing;

import java.util.Optional;

import shop.fulfillment.kernel.IssueId;
import shop.fulfillment.kernel.OrderProcessingId;
import shop.fulfillment.kernel.ParcelId;

interface OrderProcessingRepository {

    Optional<OrderFulfillmentProcess> get(String processingId);

    Optional<OrderFulfillmentProcess> findByOrderHash(String orderHash);

    Optional<OrderFulfillmentProcess> findByParcelId(ParcelId parcelId);

    OrderProcessingId nextIdentity();

    IssueId nextIssueIdentity();

    void save(OrderFulfillmentProcess processing);
}
