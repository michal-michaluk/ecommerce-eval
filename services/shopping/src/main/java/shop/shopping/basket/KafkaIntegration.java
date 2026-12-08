package shop.shopping.basket;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import shop.shopping.tools.Outbox;

@Component
@Transactional
class KafkaIntegration {

    static final String TOPIC = "basket";

    private final Outbox outbox;

    KafkaIntegration(Outbox outbox) {
        this.outbox = outbox;
    }

    @EventListener
    public void handle(Basket snapshot) {
        if (snapshot.state() == BasketState.archived) {
            outbox.delete(TOPIC, snapshot.basketId().value());
            return;
        }
        outbox.append(TOPIC, snapshot.basketId().value(), BasketMessage.from(snapshot));
    }

    record BasketMessage(String basketId, String customerId, String currency, String state, List<Line> lines,
            long revision) {

        static BasketMessage from(Basket snapshot) {
            return new BasketMessage(snapshot.basketId().value(), snapshot.customerId().value(), snapshot.currency(),
                    snapshot.state().name(), snapshot.items().stream().map(Line::from).toList(), snapshot.revision());
        }

        record Line(String offerId, int quantity, boolean selected) {

            static Line from(BasketItem item) {
                return new Line(item.offerId(), item.quantity(), item.selected());
            }
        }
    }
}
