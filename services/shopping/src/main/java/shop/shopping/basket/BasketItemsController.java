package shop.shopping.basket;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Null;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import shop.shopping.customer.Caller;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

@RestController
@RequiredArgsConstructor
class BasketItemsController {

    private final BasketService baskets;

    @PatchMapping(path = "/baskets/{basketId}/items/{offerId}", consumes = APPLICATION_JSON_VALUE,
            produces = APPLICATION_JSON_VALUE)
    BasketContent setQuantity(@PathVariable String basketId, @PathVariable String offerId,
            @RequestParam(name = "confirm_at", required = false) String confirmAt,
            @RequestBody @Valid UpdateQuantity update, @AuthenticationPrincipal Jwt caller) {
        return baskets.setQuantity(new BasketId(basketId), offerId, update.quantity(), callerOf(caller), confirmAt);
    }

    @PatchMapping(path = "/baskets/{basketId}/items", consumes = APPLICATION_JSON_VALUE,
            produces = APPLICATION_JSON_VALUE)
    BasketContent remove(@PathVariable String basketId,
            @RequestParam(name = "confirm_at", required = false) String confirmAt,
            @RequestBody @Valid RemoveItems removal, @AuthenticationPrincipal Jwt caller) {
        return baskets.remove(new BasketId(basketId), removal.scope(), removal.offerId(), callerOf(caller), confirmAt);
    }

    private static Caller callerOf(Jwt caller) {
        return Caller.of(caller.getSubject(), caller.getClaimAsString(Caller.CHANNEL_CLAIM));
    }

    record UpdateQuantity(
            @NotNull(message = "a quantity change names the quantity it sets, at least 1") Integer quantity) {
    }

    record RemoveItems(@NotNull(message = "a removal names its scope: item, selection or all") BasketRemoval scope,
            String offerId, @Null(message = "this route removes rows, it never changes a quantity") Integer quantity) {

        @AssertTrue(message = "scope item names the offer it removes")
        boolean isOfferNamed() {
            return scope != BasketRemoval.item || offerId != null;
        }
    }
}
