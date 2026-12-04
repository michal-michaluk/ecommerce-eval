package shop.shopping.basket;

import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import shop.shopping.customer.Caller;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

@RestController
@RequiredArgsConstructor
class BasketController {

    private final BasketService baskets;

    @GetMapping(path = "/baskets/{basketId}", produces = APPLICATION_JSON_VALUE)
    BasketContent read(@PathVariable String basketId,
            @RequestParam(name = "confirm_at", required = false) String confirmAt,
            @AuthenticationPrincipal Jwt caller) {
        return baskets.render(new BasketId(basketId), callerOf(caller), confirmAt);
    }

    private static Caller callerOf(Jwt caller) {
        return Caller.of(caller.getSubject(), caller.getClaimAsString(Caller.CHANNEL_CLAIM));
    }
}
