package shop.fulfillment;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.test.context.event.ApplicationEvents;

import java.util.List;

@Profile("integration-test")
@Component
public class RecordedEvents {

    private final ObjectProvider<ApplicationEvents> events;

    RecordedEvents(ObjectProvider<ApplicationEvents> events) {
        this.events = events;
    }

    public <T> List<T> of(Class<T> type) {
        return events.getObject().stream(type).toList();
    }
}
