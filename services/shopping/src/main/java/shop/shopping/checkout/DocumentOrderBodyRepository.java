package shop.shopping.checkout;

import shop.shopping.order.Order;
import shop.shopping.tools.JsonConfiguration;

final class DocumentOrderBodyRepository {

    private DocumentOrderBodyRepository() {
    }

    static String stored(Order order) {
        return JsonConfiguration.OBJECT_MAPPER.writeValueAsString(order);
    }

    static Order read(String body) {
        return JsonConfiguration.OBJECT_MAPPER.readValue(body, Order.class);
    }
}
