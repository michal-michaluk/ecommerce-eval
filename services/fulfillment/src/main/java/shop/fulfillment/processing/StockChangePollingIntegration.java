package shop.fulfillment.processing;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

import shop.fulfillment.kernel.DomainEvent;
import shop.fulfillment.kernel.StockChange;
import shop.fulfillment.kernel.StockChangePage;
import shop.fulfillment.kernel.StockCursor;
import shop.fulfillment.kernel.WarehouseStock;

@Component
class StockChangePollingIntegration {

    static final String DEFAULT_POLL_INTERVAL = "60s";

    private final Optional<WarehouseStock> warehouse;
    private final StockCursorRepository cursors;
    private final ApplicationEventPublisher publisher;
    private final Clock clock;

    StockChangePollingIntegration(Optional<WarehouseStock> warehouse, StockCursorRepository cursors,
                                  ApplicationEventPublisher publisher, Clock clock) {
        this.warehouse = warehouse;
        this.cursors = cursors;
        this.publisher = publisher;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${fulfillment.warehouse.poll-interval:" + DEFAULT_POLL_INTERVAL + "}",
            initialDelayString = "${fulfillment.warehouse.poll-interval:" + DEFAULT_POLL_INTERVAL + "}")
    @Transactional
    void poll() {
        warehouse.ifPresent(this::read);
    }

    private void read(WarehouseStock stock) {
        StockChangePage page = stock.stockChanges(watermark());
        page.changes().stream().distinct().forEach(this::publish);
        cursors.write(page.nextCursor());
    }

    private StockCursor watermark() {
        return cursors.read().orElseGet(() -> new StockCursor(Instant.now(clock).toString()));
    }

    private void publish(StockChange observation) {
        publisher.publishEvent(new DomainEvent.StockChanged(observation.productNumber(), observation.location(),
                observation.available(), observation.reserved(), observation.observedAt()));
    }
}
