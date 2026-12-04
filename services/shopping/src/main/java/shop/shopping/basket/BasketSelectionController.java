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

/**
 * {@code PATCH /baskets/{basketId}/selection} — steps 12, 13, 15 and 17 of the contract: the three checkboxes of the screen.
 *
 * <p>Selection is state and not history (RULE-10), so the command records no event and the answer is the basket the new
 * selection prices (VIEW-1): ship it, the shipment's rows change the totals; ship it for the whole basket, every row does.
 * Deselecting everything is a valid basket with an empty selection — the refusal lives at the handover, not here (RULE-9).
 *
 * <p>Like every route that answers basket content it pulls before it answers (D66), so the rows it returns are the catalog's
 * current answer, not the one they were added with — which is what makes step 15 of the contract possible without a transport.
 * A basket owned by another customer answers {@code 404 BASKET_NOT_FOUND} (D68).
 *
 * <p>It takes the offer route's {@code confirm_at} probe for the reason the read does (element 12 RULE-4, {@link ConfirmAt}): the
 * body it answers carries one delivery estimate per shipment, so a golden states the instant the dates are computed from instead of
 * asserting a day that moves every midnight (D26).
 */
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

    /**
     * The selection command: which rows it covers and whether it switches them on or off.
     *
     * <p>{@code seller} is the subject of {@code scope: shipment} — the payload groups a shipment by its seller, so that is the
     * identity the client already holds (element 01 §Data shown). It is required exactly when the scope names a shipment, and the
     * offer exactly when it names an item.
     *
     * @param scope    one item, one seller's shipment, or the whole basket
     * @param offerId  the offer, required exactly when the scope names one
     * @param seller   the seller, required exactly when the scope names a shipment
     * @param selected true to switch the rows on, false to switch them off
     */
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

        /**
         * The identity a scope cannot do without. A missing scope is not this rule's case: the {@code @NotNull} on the component
         * refuses it as the malformed request it is, and a validation rule that switches on {@code null} would answer it with a
         * {@code 500} instead.
         */
        @AssertTrue(message = "scope item names an offer and scope shipment names a seller")
        boolean isSubjectNamed() {
            return scope == null || switch (scope) {
                case item -> offerId != null;
                case shipment -> seller != null;
                case all -> true;
            };
        }
    }

    /** Element 07's three selection scopes. */
    enum Scope {
        item,
        shipment,
        all
    }
}
