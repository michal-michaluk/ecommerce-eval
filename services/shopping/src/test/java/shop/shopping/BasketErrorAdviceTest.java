package shop.shopping;

import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;

import shop.shopping.offer.Availability;
import shop.shopping.handover.HandoverFixture;
import shop.shopping.error.ShoppingException;
import shop.shopping.error.ShoppingException.Error;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static shop.shopping.basket.BasketFixture.aRefusalOf;
import static shop.shopping.money.MoneyFixture.PLN;
import static shop.shopping.money.MoneyFixture.anAmount;

/**
 * Element 07 §Error contract and element 11 §Error advice as one table: every code the service can raise answers the status its
 * contract gives it, and every body carries the code a client branches on — with the domain values that contract names and never
 * the message.
 *
 * <p>Codes no fixture-driven HTTP test can produce are pinned here and nowhere else — {@code CURRENCY_MISMATCH}, because the
 * increment's catalog sells in one currency only, {@code CONCURRENT_MODIFICATION}, because a single-threaded test cannot lose a
 * race, and every checkout refusal, because its route is another node's — and the four browsing refusals, because the routes that
 * raise them arrive with their controllers (element 14 change 4). Anything neither contract names is rethrown, which is what makes
 * the framework answer {@code 500} without a message — {@code CRM_UNAVAILABLE} included, because the adapter that raises it keeps
 * going.
 */
class BasketErrorAdviceTest {

    final BasketErrorAdvice advice = new BasketErrorAdvice();

    @Test
    void answers404WithTheIdentityTheCallerNamed() {
        assertRefused(Error.BASKET_NOT_FOUND, 404, """
                { "error": "BASKET_NOT_FOUND", "basketId": "B-7f3a" }
                """, "B-7f3a");
        assertRefused(Error.OFFER_NOT_FOUND, 404, """
                { "error": "OFFER_NOT_FOUND", "offerId": "OF-0000" }
                """, "OF-0000");
        assertRefused(Error.CHECKOUT_NOT_FOUND, 404, """
                { "error": "CHECKOUT_NOT_FOUND", "basketId": "B-9c41" }
                """, "B-9c41");
    }

    @Test
    void answersEveryRefusedCommandWith422AndItsCode() {
        assertRefused(Error.QUANTITY_NOT_POSITIVE, 422, """
                { "error": "QUANTITY_NOT_POSITIVE" }
                """, 0);
        assertRefused(Error.CURRENCY_MISMATCH, 422, """
                { "error": "CURRENCY_MISMATCH" }
                """, "EUR", "PLN");
        assertRefused(Error.OFFER_UNAVAILABLE, 422, """
                { "error": "OFFER_UNAVAILABLE" }
                """, "OF-2007");
        assertRefused(Error.NOTHING_SELECTED, 422, """
                { "error": "NOTHING_SELECTED" }
                """, "B-7f3a");
    }

    @Test
    void answersACheckoutThatTakesNoMoreWritesWith422() {
        assertRefused(Error.CHECKOUT_NOT_OPEN, 422, """
                { "error": "CHECKOUT_NOT_OPEN" }
                """, "B-7f3a", "confirmed");
        assertRefused(Error.PAYMENT_DECLINED, 422, """
                { "error": "PAYMENT_DECLINED" }
                """);
    }

    @Test
    void answersAFrozenCheckoutInTheEnvelopeAnArchivedBasketAlreadyUses() {
        assertRefused(Error.BASKET_INACTIVE, 422, """
                { "error": "BASKET_INACTIVE" }
                """, "B-7f3a", "archived");
        assertRefused(Error.CHECKOUT_FROZEN, 422, """
                { "error": "CHECKOUT_FROZEN" }
                """, "B-7f3a", "CO-1a2b3c4d", "confirmed");
    }

    @Test
    void answersAHandoverOlderThanTheOneHeldWithBothRevisions() {
        assertRefused(Error.HANDOVER_STALE, 409, """
                { "error": "HANDOVER_STALE", "revision": 2, "heldRevision": 5 }
                """, "B-7f3a", 2L, 5L);
    }

    @Test
    void answersADeliveryRefusalNamingTheMethodAndElement09sReasonWhereThereIsOne() {
        assertRefused(Error.DELIVERY_METHOD_UNKNOWN, 422, """
                { "error": "DELIVERY_METHOD_UNKNOWN", "methodCode": "INPOST_LOCKER" }
                """, "INPOST_LOCKER");
        assertRefused(Error.DELIVERY_LOCATION_MISSING, 422, """
                { "error": "DELIVERY_LOCATION_MISSING", "methodCode": "ALLEGRO_ONE_BOX" }
                """, "ALLEGRO_ONE_BOX");
        assertRefused(Error.DELIVERY_METHOD_NOT_FEASIBLE, 422, """
                { "error": "DELIVERY_METHOD_NOT_FEASIBLE", "methodCode": "ALLEGRO_ONE_BOX", "reason": "CONTENT_NOT_ELIGIBLE" }
                """, "ALLEGRO_ONE_BOX", "CONTENT_NOT_ELIGIBLE");
    }

    @Test
    void answersAnIncompleteInvoiceWithElement10sMarkersAndTheComponentsAsPayloadPaths() {
        assertRefused(Error.INVOICING_DATA_INCOMPLETE, 422, """
                {
                  "error": "INVOICING_DATA_INCOMPLETE",
                  "reasons": ["INVOICING_NIP_MISSING"],
                  "missing": ["invoice.nip"]
                }
                """, List.of("INVOICING_NIP_MISSING"), List.of("invoice.nip"));
    }

    @Test
    void answersATotalThatMovedCarryingElement08sDifferenceWhole() {
        assertRefused(Error.PRICE_CHANGED, 422, """
                {
                  "error": "PRICE_CHANGED",
                  "difference": {
                    "productValue": { "direction": "dearer", "amount": { "amount": 2000, "currency": "PLN" } },
                    "delivery": { "direction": "same", "amount": { "amount": 0, "currency": "PLN" } },
                    "totalWithDelivery": { "direction": "dearer", "amount": { "amount": 2000, "currency": "PLN" } }
                  }
                }
                """, aDifference());
    }

    @Test
    void answersAPaymentThatConfirmedAnotherAmountWithBothAmounts() {
        assertRefused(Error.PAYMENT_AMOUNT_MISMATCH, 422, """
                {
                  "error": "PAYMENT_AMOUNT_MISMATCH",
                  "confirmed": { "amount": 166880, "currency": "PLN", "kind": "charge" },
                  "total": { "amount": 164880, "currency": "PLN", "kind": "charge" }
                }
                """, anAmount(166880), anAmount(164880));
    }

    @Test
    void answersAFulfilmentThatRefusedTheOrderWithItsOwnCodeAndThePartsItNamed() {
        assertRefused(Error.FULFILMENT_REFUSED, 502, """
                { "error": "FULFILMENT_REFUSED", "code": "ORDER_INCOMPLETE", "missing": ["lines.name"] }
                """, "ORDER_INCOMPLETE", List.of("lines.name"));
    }

    @Test
    void answersAnAdapterThatDidNotAnswerWith503() {
        assertRefused(Error.PAYMENT_UNAVAILABLE, 503, """
                { "error": "PAYMENT_UNAVAILABLE" }
                """, "the payment confirmation timed out");
        assertRefused(Error.FULFILMENT_UNAVAILABLE, 503, """
                { "error": "FULFILMENT_UNAVAILABLE" }
                """, "fulfilment did not answer");
    }

    @Test
    void answersTheBrowseRefusalsInTheSameEnvelopeAndWithNoAdviceOfTheirOwn() {
        assertRefused(Error.OFFER_NOT_FOUND, 404, """
                { "error": "OFFER_NOT_FOUND", "offerId": "00000000000" }
                """, "00000000000");
        assertRefused(Error.PAGE_OUT_OF_RANGE, 404, """
                { "error": "PAGE_OUT_OF_RANGE", "page": 99, "pages": 34 }
                """, 99, 34);
        assertRefused(Error.NO_RESULTS, 404, """
                { "error": "NO_RESULTS", "applied": [ { "group": "Stan", "value": "używane" } ] }
                """, List.of(Map.of("group", "Stan", "value", "używane")));
        assertRefused(Error.QUERY_REQUIRED, 422, """
                { "error": "QUERY_REQUIRED" }
                """);
    }

    @Test
    void rethrowsTheCrmRefusalBecauseTheAdapterThatRaisesItKeepsGoing() {
        assertThatThrownBy(() -> advice.refused(aRefusalOf(Error.CRM_UNAVAILABLE, "ordered", "timeout"), aRoute()))
                .isInstanceOfSatisfying(ShoppingException.class,
                        refused -> assertThat(refused.error()).isEqualTo(Error.CRM_UNAVAILABLE));
    }

    @Test
    void answersARefusalWhoseDetailsAreNotTheValuesItsTemplateNamesWithItsCodeAlone() {
        assertRefused(Error.HANDOVER_STALE, 409, """
                { "error": "HANDOVER_STALE" }
                """, "B-7f3a", "two", "five");
        assertRefused(Error.PAYMENT_AMOUNT_MISMATCH, 422, """
                { "error": "PAYMENT_AMOUNT_MISMATCH" }
                """, "166880", "164880");
    }

    @Test
    void mapsEveryErrorTheVocabularyHoldsExceptTheOnesTheContractNeverNamesOnTheWire() {
        Set<Error> rethrown = EnumSet.noneOf(Error.class);
        for (Error error : Error.values()) {
            try {
                assertThat(advice.refused(aRefusalOf(error, "one", "two", "three"), aRoute()).getStatusCode().isError())
                        .isTrue();
            } catch (ShoppingException unmapped) {
                rethrown.add(unmapped.error());
            }
        }
        assertThat(rethrown).containsExactlyInAnyOrder(Error.QUANTITY_OUT_OF_RANGE, Error.AMOUNT_NEGATIVE,
                Error.AMOUNT_WOULD_BE_NEGATIVE, Error.AMOUNT_KIND_MISMATCH, Error.AMOUNT_OUT_OF_RANGE,
                Error.CURRENCY_UNSUPPORTED, Error.CRM_UNAVAILABLE, Error.ORDER_INCOMPLETE,
                Error.ORDER_LINE_DUPLICATE);
    }

    @Test
    void namesTheRowsThatBlockedTheHandoverAsAnArrayOfObjects() {
        assertRefused(Error.BLOCKED_BY_ITEMS, 422, """
                {
                  "error": "BLOCKED_BY_ITEMS",
                  "reasons": [ { "offerId": "OF-1002", "status": "outOfStock", "stale": false } ]
                }
                """, "B-7f3a", List.of(HandoverFixture.aRefusal("OF-1002", Availability.Status.outOfStock, false)));
    }

    @Test
    void answersAWriteThatLostTheRaceWithARetryable409() {
        assertRefused(Error.CONCURRENT_MODIFICATION, 409, """
                { "error": "CONCURRENT_MODIFICATION" }
                """, "B-7f3a");
    }

    @Test
    void answersAnOfferNobodyCouldReadWith503() {
        assertRefused(Error.OFFER_READ_UNAVAILABLE, 503, """
                { "error": "OFFER_READ_UNAVAILABLE" }
                """, "OF-1001");
    }

    @Test
    void rethrowsACodeTheContractDoesNotNameSoTheFrameworkAnswers500() {
        assertThatThrownBy(() -> advice.refused(aRefusalOf(Error.AMOUNT_NEGATIVE, -1), aRoute()))
                .isInstanceOfSatisfying(ShoppingException.class,
                        refused -> assertThat(refused.error()).isEqualTo(Error.AMOUNT_NEGATIVE));
    }

    private static MockHttpServletRequest aRoute() {
        return new MockHttpServletRequest("PATCH", "/baskets/B-7f3a/items/OF-1001");
    }

    /** Element 08's reported difference as the refusal carries it: the three movements, each a direction and an amount. */
    private static Map<String, Object> aDifference() {
        return Map.of("productValue", aMovement("dearer", 2000), "delivery", aMovement("same", 0),
                "totalWithDelivery", aMovement("dearer", 2000));
    }

    private static Map<String, Object> aMovement(String direction, long amount) {
        return Map.of("direction", direction, "amount", Map.of("amount", amount, "currency", PLN));
    }

    private void assertRefused(Error error, int status, String body, Object... details) {
        ResponseEntity<Object> answer = advice.refused(aRefusalOf(error, details), aRoute());
        assertThat(answer.getStatusCode().value()).isEqualTo(status);
        JsonAssert.assertThat(answer.getBody()).isExactlyLike(body);
    }
}
