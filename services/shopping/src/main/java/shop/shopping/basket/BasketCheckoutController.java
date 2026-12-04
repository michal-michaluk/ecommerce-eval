package shop.shopping.basket;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import shop.shopping.customer.Caller;
import shop.shopping.handover.HandoverAnswer;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

@RestController
@RequiredArgsConstructor
class BasketCheckoutController {

    private final BasketService baskets;

    @PatchMapping(path = "/baskets/{basketId}/checkout", produces = APPLICATION_JSON_VALUE)
    HandoverAnswer handOver(@PathVariable String basketId, @RequestBody(required = false) @Valid HandOver handOver,
            @AuthenticationPrincipal Jwt caller) {
        return baskets.handOver(new BasketId(basketId), callerOf(caller));
    }

    private static Caller callerOf(Jwt caller) {
        return Caller.of(caller.getSubject(), caller.getClaimAsString(Caller.CHANNEL_CLAIM));
    }

    record HandOver() {
    }
}
