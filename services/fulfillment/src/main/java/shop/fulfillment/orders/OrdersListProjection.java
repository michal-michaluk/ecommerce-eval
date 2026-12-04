package shop.fulfillment.orders;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AllArgsConstructor;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.context.event.EventListener;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import shop.fulfillment.kernel.DomainEvent;
import shop.fulfillment.kernel.Order;
import shop.fulfillment.kernel.ProcessingState;

@Component
@Transactional
@AllArgsConstructor
class OrdersListProjection {

    private final OrdersList rows;

    @EventListener
    public void handle(DomainEvent.OrderProcessingStarted started) {
        OrdersListRow row = rowOf(started.processingId().value());
        rows.save(row.startedWith(started.order()));
    }

    @EventListener
    public void handle(DomainEvent.EmployeeAssigned assigned) {
        OrdersListRow row = rowOf(assigned.processingId().value());
        rows.save(row.assignedTo(assigned.assignee()));
    }

    @EventListener
    public void handle(DomainEvent.PositionPicked picked) {
        OrdersListRow row = rowOf(picked.processingId().value());
        rows.save(row.pickingStarted());
    }

    @EventListener
    public void handle(DomainEvent.PositionPacked packed) {
        OrdersListRow row = rowOf(packed.processingId().value());
        rows.save(row.packed(packed.productNumber()));
    }

    @EventListener
    public void handle(DomainEvent.ReadyForDeliveryConfirmed confirmed) {
        OrdersListRow row = rowOf(confirmed.processingId().value());
        rows.save(row.readyForDelivery());
    }

    @EventListener
    public void handle(DomainEvent.OrderDelivered delivered) {
        OrdersListRow row = rowOf(delivered.processingId().value());
        rows.save(row.delivered());
    }

    @EventListener
    public void handle(DomainEvent.HoldPlaced hold) {
        OrdersListRow row = rowOf(hold.processingId().value());
        rows.save(row.held());
    }

    @EventListener
    public void handle(DomainEvent.OrderResumed resumed) {
        OrdersListRow row = rowOf(resumed.processingId().value());
        rows.save(row.resumed(resumed.state()));
    }

    @Transactional(readOnly = true)
    public List<OrdersListEntry> findAllCurrent() {
        return rows.findAllByOrderByPlacedAtAscProcessingIdAsc().stream()
                .map(OrdersListEntry::ofNullable)
                .filter(Objects::nonNull)
                .toList();
    }

    private OrdersListRow rowOf(String processingId) {
        return rows.findById(processingId).orElseGet(() -> new OrdersListRow(processingId));
    }

    interface OrdersList extends JpaRepository<OrdersListRow, String> {

        List<OrdersListRow> findAllByOrderByPlacedAtAscProcessingIdAsc();
    }

    @Entity
    @DynamicUpdate
    @Table(name = "orders_list")
    static class OrdersListRow {

        @Id
        @Column(name = "processing_id")
        private String processingId;
        @Version
        private long version;
        @Column(name = "state")
        private String state;
        @Column(name = "restored_state")
        private String restoredState;
        @Column(name = "assignee")
        private String assignee;
        @Column(name = "recipient")
        private String recipient;
        @Column(name = "placed_at")
        private Instant placedAt;
        @Column(name = "positions_total")
        private int positionsTotal;
        @JdbcTypeCode(SqlTypes.JSON)
        @Column(name = "packed_products")
        private List<String> packedProducts = new ArrayList<>();
        @Column(name = "picked")
        private boolean picked;
        @Column(name = "ready_for_delivery")
        private boolean readyForDelivery;
        @Column(name = "delivered")
        private boolean delivered;
        @Column(name = "held")
        private boolean held;

        protected OrdersListRow() {
        }

        OrdersListRow(String processingId) {
            this.processingId = processingId;
        }

        String processingId() {
            return processingId;
        }

        String state() {
            return state;
        }

        String assignee() {
            return assignee;
        }

        String recipient() {
            return recipient;
        }

        Instant placedAt() {
            return placedAt;
        }

        int positionsTotal() {
            return positionsTotal;
        }

        int positionsPacked() {
            return packedProducts.size();
        }

        OrdersListRow startedWith(Order order) {
            this.recipient = order.invoicing().buyerName();
            this.placedAt = order.placedAt();
            this.positionsTotal = order.lines().size();
            return refreshed();
        }

        OrdersListRow assignedTo(String employeeId) {
            this.assignee = employeeId;
            return refreshed();
        }

        OrdersListRow pickingStarted() {
            this.picked = true;
            return refreshed();
        }

        OrdersListRow packed(String productNumber) {
            if (!packedProducts.contains(productNumber)) {
                packedProducts.add(productNumber);
            }
            return refreshed();
        }

        OrdersListRow readyForDelivery() {
            this.readyForDelivery = true;
            return refreshed();
        }

        OrdersListRow delivered() {
            this.delivered = true;
            return refreshed();
        }

        OrdersListRow held() {
            this.held = true;
            return refreshed();
        }

        OrdersListRow resumed(ProcessingState restored) {
            this.held = false;
            this.restoredState = restored.name();
            return refreshed();
        }

        private OrdersListRow refreshed() {
            this.state = derivedState().name();
            return this;
        }

        private ProcessingState derivedState() {
            if (held) {
                return ProcessingState.ON_HOLD;
            }
            return reachedState();
        }

        private ProcessingState reachedState() {
            if (delivered) {
                return ProcessingState.DELIVERED;
            }
            return readyForDelivery
                    ? ProcessingState.READY_FOR_DELIVERY
                    : furthest(packedState(), restoredState);
        }

        private ProcessingState packedState() {
            return allPositionsPacked() ? ProcessingState.PACKED : unpackedState();
        }

        private ProcessingState unpackedState() {
            if (picked) {
                return ProcessingState.PICKING;
            }
            return assignee == null ? ProcessingState.PENDING : ProcessingState.ASSIGNED;
        }

        private boolean allPositionsPacked() {
            return positionsTotal > 0 && positionsPacked() == positionsTotal;
        }

        private static ProcessingState furthest(ProcessingState reached, String restored) {
            if (restored == null) {
                return reached;
            }
            ProcessingState restoredState = ProcessingState.valueOf(restored);
            return reached.ordinal() >= restoredState.ordinal() ? reached : restoredState;
        }
    }
}
