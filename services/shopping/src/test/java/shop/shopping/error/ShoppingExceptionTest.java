package shop.shopping.error;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import shop.shopping.money.MoneyFixture;

import static org.assertj.core.api.Assertions.assertThat;
import static shop.shopping.error.ShoppingException.Error.CHECKOUT_FROZEN;
import static shop.shopping.error.ShoppingException.Error.CHECKOUT_NOT_FOUND;
import static shop.shopping.error.ShoppingException.Error.CHECKOUT_NOT_OPEN;
import static shop.shopping.error.ShoppingException.Error.CRM_UNAVAILABLE;
import static shop.shopping.error.ShoppingException.Error.DELIVERY_LOCATION_MISSING;
import static shop.shopping.error.ShoppingException.Error.DELIVERY_METHOD_NOT_FEASIBLE;
import static shop.shopping.error.ShoppingException.Error.DELIVERY_METHOD_UNKNOWN;
import static shop.shopping.error.ShoppingException.Error.FULFILMENT_REFUSED;
import static shop.shopping.error.ShoppingException.Error.FULFILMENT_UNAVAILABLE;
import static shop.shopping.error.ShoppingException.Error.INVOICING_DATA_INCOMPLETE;
import static shop.shopping.error.ShoppingException.Error.ORDER_INCOMPLETE;
import static shop.shopping.error.ShoppingException.Error.ORDER_LINE_DUPLICATE;
import static shop.shopping.error.ShoppingException.Error.PAYMENT_AMOUNT_MISMATCH;
import static shop.shopping.error.ShoppingException.Error.PAYMENT_DECLINED;
import static shop.shopping.error.ShoppingException.Error.PAYMENT_UNAVAILABLE;
import static shop.shopping.error.ShoppingException.Error.PRICE_CHANGED;

/**
 * Element 11 §Error advice: every refusal the checkout slice answers the wire with is one constant of the service's single error
 * enum, and each constant owns the message its details render into — so no adapter parses a message and no caller matches on one
 * (D48).
 *
 * <p>{@code CHECKOUT_NOT_READY} is absent on purpose: a guard refusal raises no error at all (element 10 rule 5), because the
 * refusing handler renders that refusal from the verdict it already holds. The reason markers the refusals carry — element 09's
 * and element 10's §Reason codes — are strings on the wire, so they are details here and never constants, and both absences are
 * asserted below: the vocabulary the checkout slice adds is exactly its own codes, plus the two composition preconditions that
 * answer no client at all (element 06 RULE-4, RULE-6).
 */
class ShoppingExceptionTest {

    private static final List<String> BASKET_VOCABULARY = List.of(
            "QUANTITY_NOT_POSITIVE", "QUANTITY_OUT_OF_RANGE", "CURRENCY_MISMATCH", "AMOUNT_NEGATIVE",
            "AMOUNT_WOULD_BE_NEGATIVE", "AMOUNT_KIND_MISMATCH", "AMOUNT_OUT_OF_RANGE", "CURRENCY_UNSUPPORTED",
            "BASKET_NOT_FOUND", "OFFER_NOT_FOUND", "OFFER_UNAVAILABLE", "NOTHING_SELECTED", "BLOCKED_BY_ITEMS",
            "BASKET_INACTIVE", "CONCURRENT_MODIFICATION", "HANDOVER_STALE", "OFFER_READ_UNAVAILABLE");

    static Stream<Arguments> checkoutRefusals() {
        return Stream.of(
                Arguments.of(CHECKOUT_FROZEN, "basket B-7f3a was handed over while checkout CO-1a2b3c4d is confirmed",
                        List.of("B-7f3a", "CO-1a2b3c4d", "confirmed")),
                Arguments.of(CHECKOUT_NOT_FOUND, "no checkout for basket B-7f3a", List.of("B-7f3a")),
                Arguments.of(CHECKOUT_NOT_OPEN, "checkout for basket B-7f3a is ordered, only an open checkout changes",
                        List.of("B-7f3a", "ordered")),
                Arguments.of(DELIVERY_METHOD_UNKNOWN, "delivery method INPOST_LOCKER is not offered",
                        List.of("INPOST_LOCKER")),
                Arguments.of(DELIVERY_LOCATION_MISSING,
                        "delivery method ALLEGRO_ONE_BOX needs a destination of its own kind",
                        List.of("ALLEGRO_ONE_BOX")),
                Arguments.of(DELIVERY_METHOD_NOT_FEASIBLE,
                        "delivery method ALLEGRO_ONE_BOX cannot carry this content, CONTENT_NOT_ELIGIBLE",
                        List.of("ALLEGRO_ONE_BOX", "CONTENT_NOT_ELIGIBLE")),
                Arguments.of(INVOICING_DATA_INCOMPLETE,
                        "invoicing is incomplete, [INVOICING_NIP_MISSING] with [invoice.nip] absent",
                        List.of(List.of("INVOICING_NIP_MISSING"), List.of("invoice.nip"))),
                Arguments.of(PRICE_CHANGED,
                        "the total moved after it was rendered, the difference is totalWithDelivery dearer 2000 PLN",
                        List.of("totalWithDelivery dearer 2000 PLN")),
                Arguments.of(PAYMENT_UNAVAILABLE, "the payment confirmation did not answer, timeout", List.of("timeout")),
                Arguments.of(PAYMENT_AMOUNT_MISMATCH,
                        "the payment confirmed Money[amount=166880, currency=PLN, kind=charge] but the total is "
                                + "Money[amount=164880, currency=PLN, kind=charge]",
                        List.of(MoneyFixture.anAmount(166880), MoneyFixture.anAmount(164880))),
                Arguments.of(PAYMENT_DECLINED, "the payment was declined", List.of()),
                Arguments.of(ORDER_INCOMPLETE, "the order is incomplete, delivery is absent", List.of("delivery")),
                Arguments.of(ORDER_LINE_DUPLICATE, "the order carries two lines for product 75423", List.of("75423")),
                Arguments.of(FULFILMENT_REFUSED,
                        "fulfilment refused the order with ORDER_INCOMPLETE, [lines.name] missing",
                        List.of("ORDER_INCOMPLETE", List.of("lines.name"))),
                Arguments.of(FULFILMENT_UNAVAILABLE, "fulfilment did not answer, 401", List.of("401")),
                Arguments.of(CRM_UNAVAILABLE, "the CRM did not answer getCustomerData, timeout",
                        List.of("getCustomerData", "timeout")));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("checkoutRefusals")
    void rendersTheValuesItsTemplateNames(ShoppingException.Error error, String message, List<Object> details) {
        ShoppingException refusal = new ShoppingException(error, details.toArray());

        assertThat(refusal.error()).isEqualTo(error);
        assertThat(refusal.getMessage()).isEqualTo(message);
        assertThat(refusal.details()).containsExactlyElementsOf(details);
    }

    @Test
    void addsTheCheckoutVocabularyAndNothingElse() {
        List<String> vocabulary = Arrays.stream(ShoppingException.Error.values()).map(Enum::name).toList();

        assertThat(vocabulary).filteredOn(name -> !BASKET_VOCABULARY.contains(name))
                .containsExactly("CHECKOUT_FROZEN", "CHECKOUT_NOT_FOUND", "CHECKOUT_NOT_OPEN", "DELIVERY_METHOD_UNKNOWN",
                        "DELIVERY_LOCATION_MISSING", "DELIVERY_METHOD_NOT_FEASIBLE", "INVOICING_DATA_INCOMPLETE",
                        "PRICE_CHANGED", "PAYMENT_UNAVAILABLE", "PAYMENT_AMOUNT_MISMATCH", "PAYMENT_DECLINED",
                        "ORDER_INCOMPLETE", "ORDER_LINE_DUPLICATE", "FULFILMENT_REFUSED", "FULFILMENT_UNAVAILABLE",
                        "CRM_UNAVAILABLE");
    }

    @Test
    void keepsTheGuardVerdictAndItsReasonMarkersOutOfTheVocabulary() {
        List<String> vocabulary = Arrays.stream(ShoppingException.Error.values()).map(Enum::name).toList();

        assertThat(vocabulary).doesNotContain("CHECKOUT_NOT_READY", "DELIVERY_NOT_CHOSEN", "RECIPIENT_MISSING",
                "OFFER_DETAILS_MISSING", "INVOICING_NIP_MISSING", "INVOICING_BUYER_NAME_MISSING", "METHOD_UNKNOWN",
                "LOCATION_REQUIRED", "CONTENT_NOT_ELIGIBLE");
    }
}
