package shop.shopping.basket;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

import java.util.List;

@JsonTypeInfo(use = JsonTypeInfo.Id.NAME)
@JsonSubTypes({
        @JsonSubTypes.Type(value = DomainEvent.AddedToBasket.class, name = "AddedToBasket_v1"),
        @JsonSubTypes.Type(value = DomainEvent.BasketQuantityChanged.class, name = "BasketQuantityChanged_v1"),
        @JsonSubTypes.Type(value = DomainEvent.RemovedFromBasket.class, name = "RemovedFromBasket_v1"),
        @JsonSubTypes.Type(value = DomainEvent.GoToCheckout.class, name = "GoToCheckout_v1")
})
sealed interface DomainEvent {

    record AddedToBasket(BasketId basketId, String offerId, int quantity) implements DomainEvent {
    }

    record BasketQuantityChanged(BasketId basketId, String offerId, int from, int to) implements DomainEvent {
    }

    record RemovedFromBasket(BasketId basketId, String offerId) implements DomainEvent {
    }

    record GoToCheckout(BasketId basketId, List<String> selection) implements DomainEvent {

        public GoToCheckout {
            selection = List.copyOf(selection);
        }
    }
}
