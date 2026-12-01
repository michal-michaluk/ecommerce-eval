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

import shop.shopping.kernel.ShoppingException;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

/**
 * The four routes of element 11 — one read that renders the whole page, two whole-block replacements and the one command that
 * creates an order — each demanding {@code SCOPE_customer} in {@code AppConfiguration}'s matrix and each answering ownership
 * before anything else (D68).
 *
 * <p><strong>Thin by contract.</strong> The transport validates the shape, maps the body onto this slice's vocabulary and answers
 * what {@link CheckoutProcessService} decided: no amount, no verdict and no state transition is computed here
 * ({@code http.thin-controller}). The one thing it renders itself is a refusal that is deliberately <em>not</em> an error — element
 * 10's {@code 422 CHECKOUT_NOT_READY} — because a guard verdict raises no {@link ShoppingException} (element 10 rule 5) and the
 * confirm's answer already holds it: {@code reasons[]} in C1 → C5 order beside the {@code missing[]} paths, in the same envelope the
 * advice writes (element 11 §Guard reason codes, D37). fulfilment's two outcomes follow the same rule, because both are decisions
 * the one transaction committed — the definite refusal released the checkout, the unknown one left it confirmed (D38).
 *
 * <p><strong>Three bodies are stated twice, on purpose.</strong> {@code 422 CHECKOUT_NOT_READY}, {@code 502 FULFILMENT_REFUSED} and
 * {@code 503 FULFILMENT_UNAVAILABLE} are answers the one transaction <em>committed</em>, so no exception can carry them and
 * {@code BasketErrorAdvice} — the wire's one owner for everything a route raises — cannot render them (D38, element 11 §Error advice).
 * They are restated here in element 11 §4's own shapes and pinned by {@code CheckoutConfirmTest}'s strict goldens, so the two renderings
 * cannot drift in silence; every other refusal of these four routes still leaves as a {@link ShoppingException} and is rendered once.
 *
 * <p><strong>{@code basketId} is the only identity a client calls by.</strong> The checkout is keyed by its basket — one checkout per
 * basket, ever (basket D32) — so {@code checkoutId} is answered and never addressed (element 11 §Route table, D41). The verb split is
 * the basket's own: {@code PATCH} replaces a block that already exists, and only the guarded action is a {@code POST}, because it
 * creates a resource and must never create a second one (element 11 §4, RULE-12).
 *
 * <p><strong>Money on the wire is the basket's shape</strong> — {@code amount}, {@code currency}, {@code kind}, in units of
 * 10^-(decimals+1) (basket D34) — so one client renders both pages with one renderer; the one exception is element 08's
 * {@code difference}, whose {@code direction} carries the sign because an amount never goes negative.
 */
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

    /** {@code 502} for the definite refusal, {@code 503} for the unknown one — the two codes element 11 §4 splits (D38). */
    private static HttpStatus statusOf(ShoppingException.Error error) {
        return error == ShoppingException.Error.FULFILMENT_REFUSED ? HttpStatus.BAD_GATEWAY
                : HttpStatus.SERVICE_UNAVAILABLE;
    }

    /**
     * The confirm's own refusal bodies — the three shapes element 11 §4 states, exactly as the advice spells them, so one client
     * reads one vocabulary whether a refusal was raised or answered (element 11 §Error advice, D37).
     *
     * @param error   the wire code
     * @param code    fulfilment's own code, present only on {@code 502 FULFILMENT_REFUSED}
     * @param missing the absent components, present on {@code 502} and on element 10's C3/C4 refusals
     * @param reasons element 10's codes in C1 → C5 order, present only on {@code 422 CHECKOUT_NOT_READY}
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record Refusal(String error, String code, List<String> missing, List<String> reasons) {

        static Refusal guard(GuardVerdict verdict) {
            return new Refusal(CHECKOUT_NOT_READY, null, verdict.missing(), verdict.reasons());
        }

        /**
         * Fulfilment's own answer: its code and the components it named on a definite refusal, and the code alone when the outcome
         * is unknown — an unavailable fulfilment named neither (D38, element 12 §Answers).
         */
        static Refusal fulfilment(ConfirmationOutcome.Refused refused) {
            return refused.error() == ShoppingException.Error.FULFILMENT_REFUSED
                    ? new Refusal(refused.error().name(), refused.code(), refused.missing(), null)
                    : new Refusal(refused.error().name(), null, null, null);
        }
    }
}
