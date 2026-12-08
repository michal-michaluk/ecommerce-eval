package shop.fulfillment.processing;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import shop.fulfillment.kernel.FulfillmentException;
import shop.fulfillment.kernel.OrderPosition;
import shop.fulfillment.kernel.PositionState;
import shop.fulfillment.kernel.ProductId;
import shop.fulfillment.kernel.StockAtLocation;

record PickListCalculation(PickListOrder order, PickListSplit split) {

    enum PickListOrder {
        LOCATION_CODE,
        SCARCITY_FIRST
    }

    enum PickListSplit {
        MULTI_LOCATION,
        SINGLE_LOCATION
    }

    static PickListCalculation defaultRules() {
        return new PickListCalculation(PickListOrder.LOCATION_CODE, PickListSplit.MULTI_LOCATION);
    }

    PickList calculate(OrderProcessing processing, Map<ProductId, List<StockAtLocation>> stock, Instant at) {
        List<PickList.PickListLine> planned = linesOf(processing.positions(), stock, split);
        List<PickList.PickListLine> placed = placedOnWalk(planned, order);
        return new PickList(processing.processingId().value(), at, placed, shortfallsOf(planned));
    }

    private static List<PickList.PickListLine> linesOf(List<OrderPosition> positions,
                                                       Map<ProductId, List<StockAtLocation>> stock,
                                                       PickListSplit split) {
        return positions.stream()
                .filter(position -> position.state() == PositionState.PENDING)
                .map(position -> lineOf(position, stock, split))
                .toList();
    }

    private static PickList.PickListLine lineOf(OrderPosition position,
                                                Map<ProductId, List<StockAtLocation>> stock,
                                                PickListSplit split) {
        return PickList.PickListLine.builder()
                .productNumber(position.productNumber())
                .name(position.name())
                .quantity(position.quantity())
                .state(position.state().wireName())
                .locations(stopsOf(position, stock, split))
                .build();
    }

    private static List<PickList.Stop> stopsOf(OrderPosition position,
                                               Map<ProductId, List<StockAtLocation>> stock,
                                               PickListSplit split) {
        List<StockAtLocation> places = placesOf(position.productNumber(), stock);
        if (split == PickListSplit.SINGLE_LOCATION) {
            return places.stream()
                    .filter(place -> place.available() >= position.quantity())
                    .findFirst()
                    .map(place -> List.of(stopAt(position, place, position.quantity())))
                    .orElse(List.of());
        }
        return walk(position, places);
    }

    private static List<PickList.Stop> walk(OrderPosition position, List<StockAtLocation> places) {
        List<PickList.Stop> stops = new ArrayList<>();
        int left = position.quantity();
        for (StockAtLocation place : places) {
            if (left == 0) {
                break;
            }
            int take = Math.min(left, place.available());
            stops.add(stopAt(position, place, take));
            left = left - take;
        }
        return stops;
    }

    private static List<StockAtLocation> placesOf(String productNumber,
                                                  Map<ProductId, List<StockAtLocation>> stock) {
        List<StockAtLocation> observations = Optional.ofNullable(stock.get(new ProductId(productNumber)))
                .orElseThrow(() -> new FulfillmentException(
                        FulfillmentException.Error.STOCK_OBSERVATION_MISSING, productNumber));
        return observations.stream()
                .filter(place -> place.available() > 0)
                .sorted(Comparator.comparing(StockAtLocation::code))
                .toList();
    }

    private static PickList.Stop stopAt(OrderPosition position, StockAtLocation place, int take) {
        return PickList.Stop.builder()
                .walkOrder(0)
                .productNumber(position.productNumber())
                .location(place.code().value())
                .quantityToTake(take)
                .available(place.available())
                .reserved(place.reserved())
                .build();
    }

    private static List<PickList.PickListLine> placedOnWalk(List<PickList.PickListLine> lines, PickListOrder order) {
        List<PickList.Stop> walk = numberedWalk(lines, order);
        return lines.stream()
                .map(line -> line.withLocations(stopsOf(walk, line.productNumber())))
                .toList();
    }

    private static List<PickList.Stop> numberedWalk(List<PickList.PickListLine> lines, PickListOrder order) {
        List<PickList.Stop> planned = new ArrayList<>();
        lines.forEach(line -> planned.addAll(line.locations()));
        planned.sort(comparatorFor(order));
        List<PickList.Stop> walk = new ArrayList<>();
        for (int index = 0; index < planned.size(); index++) {
            walk.add(planned.get(index).atWalkOrder(index + 1));
        }
        return List.copyOf(walk);
    }

    private static List<PickList.Stop> stopsOf(List<PickList.Stop> walk, String productNumber) {
        return walk.stream()
                .filter(stop -> stop.productNumber().equals(productNumber))
                .toList();
    }

    private static Comparator<PickList.Stop> comparatorFor(PickListOrder order) {
        Comparator<PickList.Stop> byCode = Comparator.comparing(PickList.Stop::location)
                .thenComparing(PickList.Stop::productNumber);
        if (order == PickListOrder.SCARCITY_FIRST) {
            return Comparator.comparing(PickList.Stop::takesLastUnits).reversed().thenComparing(byCode);
        }
        return byCode;
    }

    private static List<PickList.Shortfall> shortfallsOf(List<PickList.PickListLine> lines) {
        return lines.stream()
                .filter(line -> line.quantityPlanned() < line.quantity())
                .map(line -> new PickList.Shortfall(line.productNumber(), line.quantity() - line.quantityPlanned()))
                .toList();
    }
}
