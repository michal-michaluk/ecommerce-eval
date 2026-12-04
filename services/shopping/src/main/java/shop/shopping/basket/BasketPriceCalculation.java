package shop.shopping.basket;

import java.util.List;
import java.util.Objects;

import shop.shopping.customer.Channel;
import shop.shopping.delivery.DeliveryRates;
import shop.shopping.offer.Availability;
import shop.shopping.money.Money;
import shop.shopping.money.Totals;

record BasketPriceCalculation(DeliveryRates delivery) {

    BasketPriceCalculation {
        Objects.requireNonNull(delivery, "delivery");
    }

    Totals calculate(Basket basket, Channel channel) {
        List<BasketItem> counted = countedItems(basket);
        Money productValue = counted.stream()
                .map(item -> item.lastKnown().currentPrice().times(item.quantity()))
                .reduce(Money.zero(basket.currency()), Money::plus);
        Money discountValue = counted.stream()
                .map(item -> item.lastKnown().discount().times(item.quantity()))
                .reduce(Money.zero(basket.currency(), Money.Kind.discount), Money::plus);
        Money deliveryValue = deliveryValueOf(counted, basket, channel);
        return new Totals(productValue, discountValue, deliveryValue, productValue.plus(deliveryValue));
    }

    private Money deliveryValueOf(List<BasketItem> counted, Basket basket, Channel channel) {
        if (counted.isEmpty()) {
            return Money.zero(basket.currency());
        }
        List<String> shipments = counted.stream().map(BasketItem::seller).distinct().toList();
        return delivery.rateFor(channel, basket.currency()).times(shipments.size());
    }

    private static List<BasketItem> countedItems(Basket basket) {
        return basket.items().stream()
                .filter(item -> item.selected() && item.availability().status() != Availability.Status.unavailable)
                .toList();
    }
}
