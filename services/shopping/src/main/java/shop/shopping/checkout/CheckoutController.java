package shop.shopping.checkout;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import shop.shopping.error.ShoppingException;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

@RestController
@RequiredArgsConstructor
class CheckoutController {

    static final String CHECKOUT_NOT_READY = "CHECKOUT_NOT_READY";

    private final CheckoutProcessService checkouts;

    @GetMapping(path = "/checkouts/{basketId}", produces = APPLICATION_JSON_VALUE)
    CheckoutView view(@PathVariable String basketId, @AuthenticationPrincipal Jwt caller) {
        return checkouts.view(basketId, caller.getSubject());
    }

    @PatchMapping(path = "/checkouts/{basketId}/delivery", consumes = APPLICATION_JSON_VALUE,
            produces = APPLICATION_JSON_VALUE)
    CheckoutView chooseDelivery(@PathVariable String basketId, @RequestBody @Valid ChooseDelivery delivery,
            @AuthenticationPrincipal Jwt caller) {
        return checkouts.chooseDelivery(basketId, caller.getSubject(), delivery);
    }

    @PatchMapping(path = "/checkouts/{basketId}/recipient", consumes = APPLICATION_JSON_VALUE,
            produces = APPLICATION_JSON_VALUE)
    CheckoutView saveRecipient(@PathVariable String basketId, @RequestBody @Valid SaveRecipient recipient,
            @AuthenticationPrincipal Jwt caller) {
        return checkouts.saveRecipient(basketId, caller.getSubject(), recipient);
    }

    @PostMapping(path = "/checkouts/{basketId}/confirmation", consumes = APPLICATION_JSON_VALUE,
            produces = APPLICATION_JSON_VALUE)
    ResponseEntity<Object> confirm(@PathVariable String basketId, @RequestBody @Valid ConfirmCheckout confirmation,
            @AuthenticationPrincipal Jwt caller) {
        return answerOf(checkouts.confirm(basketId, caller.getSubject(), confirmation.revision()));
    }

    private static ResponseEntity<Object> answerOf(ConfirmationOutcome outcome) {
        return switch (outcome) {
            case ConfirmationOutcome.Accepted accepted -> accepted(accepted);
            case ConfirmationOutcome.NotReady notReady -> ResponseEntity.status(HttpStatus.UNPROCESSABLE_CONTENT)
                    .body(Refusal.guard(notReady.verdict()));
            case ConfirmationOutcome.Refused refused -> ResponseEntity
                    .status(statusOf(refused.error()))
                    .body(Refusal.fulfilment(refused));
        };
    }

    private static ResponseEntity<Object> accepted(ConfirmationOutcome.Accepted accepted) {
        return ResponseEntity.status(accepted.created() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(accepted.confirmation());
    }

    private static HttpStatus statusOf(ShoppingException.Error error) {
        return error == ShoppingException.Error.FULFILMENT_REFUSED ? HttpStatus.BAD_GATEWAY
                : HttpStatus.SERVICE_UNAVAILABLE;
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record Refusal(String error, String code, List<String> missing, List<String> reasons) {

        static Refusal guard(GuardVerdict verdict) {
            return new Refusal(CHECKOUT_NOT_READY, null, verdict.missing(), verdict.reasons());
        }

        static Refusal fulfilment(ConfirmationOutcome.Refused refused) {
            return refused.error() == ShoppingException.Error.FULFILMENT_REFUSED
                    ? new Refusal(refused.error().name(), refused.code(), refused.missing(), null)
                    : new Refusal(refused.error().name(), null, null, null);
        }
    }
}
