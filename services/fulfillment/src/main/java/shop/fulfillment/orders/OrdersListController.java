package shop.fulfillment.orders;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

@RestController
@RequiredArgsConstructor
class OrdersListController {

    private final OrdersListProjection orders;

    @GetMapping(path = "/orders", produces = APPLICATION_JSON_VALUE)
    OrdersPage list() {
        return new OrdersPage(orders.findAllCurrent());
    }

    record OrdersPage(List<OrdersListEntry> items) {
    }
}
