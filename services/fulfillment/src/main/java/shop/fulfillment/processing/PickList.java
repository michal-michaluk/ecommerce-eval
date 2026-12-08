package shop.fulfillment.processing;

import lombok.Builder;

import java.time.Instant;
import java.util.List;

import shop.fulfillment.kernel.FulfillmentException;

record PickList(String processingId, Instant generatedAt, List<PickListLine> lines, List<Shortfall> shortfalls) {

    PickList {
        lines = List.copyOf(lines);
        shortfalls = List.copyOf(shortfalls);
    }

    @Builder
    record PickListLine(String productNumber, String name, int quantity, String state, List<Stop> locations) {

        PickListLine {
            locations = List.copyOf(locations);
        }

        PickListLine withLocations(List<Stop> locations) {
            return new PickListLine(productNumber, name, quantity, state, locations);
        }

        int quantityPlanned() {
            return locations.stream().mapToInt(Stop::quantityToTake).sum();
        }
    }

    @Builder(toBuilder = true)
    record Stop(
            int walkOrder,
            String productNumber,
            String location,
            int quantityToTake,
            int available,
            int reserved) {

        Stop {
            if (quantityToTake < 1) {
                throw new FulfillmentException(FulfillmentException.Error.QUANTITY_NOT_POSITIVE, quantityToTake);
            }
        }

        Stop atWalkOrder(int walkOrder) {
            return toBuilder().walkOrder(walkOrder).build();
        }

        boolean takesLastUnits() {
            return quantityToTake == available;
        }
    }

    record Shortfall(String productNumber, int missingQuantity) {

        Shortfall {
            if (missingQuantity < 1) {
                throw new FulfillmentException(FulfillmentException.Error.QUANTITY_NOT_POSITIVE, missingQuantity);
            }
        }
    }
}
