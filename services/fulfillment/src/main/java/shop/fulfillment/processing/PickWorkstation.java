package shop.fulfillment.processing;

import lombok.Builder;

import java.util.List;

import shop.fulfillment.kernel.OrderPosition;
import shop.fulfillment.kernel.PositionState;

@Builder
record PickWorkstation(
        String processingId,
        String state,
        String assignee,
        String positionProgress,
        List<Position> positions) {

    PickWorkstation {
        positions = List.copyOf(positions);
    }

    @Builder
    record Position(String productNumber, String name, int quantity, String state, List<PickList.Stop> locations) {

        Position {
            locations = List.copyOf(locations);
        }

        static Position of(OrderPosition position, PickList pickList) {
            return new Position(position.productNumber(), position.name(), position.quantity(),
                    position.state().wireName(), stopsOf(pickList, position.productNumber()));
        }

        private static List<PickList.Stop> stopsOf(PickList pickList, String productNumber) {
            return pickList.lines().stream()
                    .filter(line -> line.productNumber().equals(productNumber))
                    .findFirst()
                    .map(PickList.PickListLine::locations)
                    .orElse(List.of());
        }
    }

    static PickWorkstation of(OrderProcessing processing, PickList pickList) {
        return new PickWorkstation(processing.processingId().value(), processing.state().wireName(),
                processing.assignee(), progressOf(processing),
                processing.positions().stream().map(position -> Position.of(position, pickList)).toList());
    }

    private static String progressOf(OrderProcessing processing) {
        long packed = processing.positions().stream()
                .filter(position -> position.state() == PositionState.PACKED)
                .count();
        return packed + "/" + processing.positions().size() + " packed";
    }
}
