package shop.shopping.basket;

import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import shop.shopping.customer.CustomerId;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

@RestController
@RequiredArgsConstructor
class BasketsController {

    private final BasketsProjection baskets;

    @GetMapping(path = "/baskets", produces = APPLICATION_JSON_VALUE)
    Baskets list(@AuthenticationPrincipal Jwt caller) {
        return new Baskets(baskets.summariesOf(new CustomerId(caller.getSubject())));
    }

    record Baskets(List<BasketSummary> baskets) {
    }
}
