package shop.fulfillment.processing;

import java.util.Optional;

import shop.fulfillment.kernel.StockCursor;

interface StockCursorRepository {

    Optional<StockCursor> read();

    void write(StockCursor cursor);
}
