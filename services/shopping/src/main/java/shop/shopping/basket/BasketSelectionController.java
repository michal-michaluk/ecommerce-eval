package shop.shopping.basket;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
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
class BasketSelectionController {

    private final BasketService baskets;

    @PatchMapping(path = "/baskets/{basketId}/selection", consumes = APPLICATION_JSON_VALUE,
            produces = APPLICATION_JSON_VALUE)
    BasketContent select(@PathVariable String basketId,
            @RequestParam(name = "confirm_at", required = false) String confirmAt,
            @RequestBody @Valid SelectItems command, @AuthenticationPrincipal Jwt caller) {
        return baskets.updateSelection(new BasketId(basketId), command.asSelection(), command.selected(),
                callerOf(caller), confirmAt);
    }

    private static Caller callerOf(Jwt caller) {
        return Caller.of(caller.getSubject(), caller.getClaimAsString(Caller.CHANNEL_CLAIM));
    }

    record SelectItems(@NotNull(message = "a selection names its scope: item, shipment or all") Scope scope,
            String offerId, String seller,
            @NotNull(message = "a selection says whether its rows are selected: true or false") Boolean selected) {

        BasketSelection asSelection() {
            return switch (scope) {
                case item -> new BasketSelection.Item(offerId);
                case shipment -> new BasketSelection.Shipment(seller);
                case all -> new BasketSelection.All();
            };
        }

        @AssertTrue(message = "scope item names an offer and scope shipment names a seller")
        boolean isSubjectNamed() {
            return scope == null || switch (scope) {
                case item -> offerId != null;
                case shipment -> seller != null;
                case all -> true;
            };
        }
    }

    enum Scope {
        item,
        shipment,
        all
    }
}
