package shop.fulfillment.customer;

import java.time.Instant;
import java.util.List;

import shop.fulfillment.kernel.Address;
import shop.fulfillment.kernel.DeliveryLocation;
import shop.fulfillment.kernel.Order;
import shop.fulfillment.kernel.OrderLine;
import shop.fulfillment.kernel.ProcessingState;

record CustomerState(String state, List<Line> lines, Delivery delivery, List<Step> legs) {

    CustomerState {
        lines = List.copyOf(lines);
        legs = List.copyOf(legs);
    }

    record Line(String productNumber, String name, int quantity) {

        static Line of(OrderLine line) {
            return new Line(line.productNumber(), line.name(), line.quantity());
        }
    }

    record Delivery(String methodCode, Location location) {

        static Delivery of(shop.fulfillment.kernel.Delivery delivery) {
            return new Delivery(delivery.methodCode(), Location.of(delivery.location()));
        }
    }

    record Location(String kind, String pointId, Address address) {

        static Location of(DeliveryLocation location) {
            return new Location(location.kind().name(), location.pointId(), location.address());
        }
    }

    record Step(String leg, Instant at) {
    }

    static CustomerState ofNullable(CustomerStateProjection.CustomerStateRow row, List<Step> legs) {
        Order order = row.order();
        if (row.state() == null || order == null) {
            return null;
        }
        return new CustomerState(ProcessingState.valueOf(row.state()).wireName(),
                order.lines().stream().map(Line::of).toList(), Delivery.of(order.delivery()), legs);
    }
}
