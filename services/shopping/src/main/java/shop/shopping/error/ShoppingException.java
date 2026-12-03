package shop.shopping.error;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * The only exception this service raises. An unchecked failure carries the error type — which owns the message — and the
 * domain values a caller or an adapter may need, so no caller matches on a message string and no domain error needs its own
 * class (register D48, {@code error-handling.md}).
 *
 * <p>It lives in {@code error/} because it is one of the shared model packages all three slices of the context may read: the money
 * type, the basket aggregate, the checkout and the browsing adapters all refuse with this type, and no slice may name another
 * slice's type.
 *
 * <p>It is transport-free: no status code, no header, no HTTP type. The service's error advice maps {@link #error()} to a
 * status and a code and renders {@link #details()} as the offending values.
 */
public class ShoppingException extends RuntimeException {

    /**
     * The service's whole error vocabulary, each constant owning its message template.
     *
     * <p>The specification names these by code: {@code QUANTITY_NOT_POSITIVE}, {@code CURRENCY_MISMATCH},
     * {@code BASKET_NOT_FOUND}, {@code OFFER_NOT_FOUND}, {@code NOTHING_SELECTED}, {@code BLOCKED_BY_ITEMS},
     * {@code BASKET_INACTIVE} and {@code OFFER_READ_UNAVAILABLE} (element 07 §Error contract, element 09 §Failure outcomes).
     * {@code CONCURRENT_MODIFICATION} is the doctrine's own name for a write that lost the race
     * ({@code error-handling.md}, register D48), not an element-07 code.
     *
     * <p>The remaining constants are the refusals a rule states but leaves unnamed: the quantity of an {@code unavailable}
     * row cannot change (D19), an amount is never stored negative and a discount is never added to a charge (element 03
     * RULE-6), the fine unit cannot hold the result (element 03 RULE-3/RULE-4), a code without a decimal scale carries no
     * amount (element 03 RULE-2, D21) and a merged quantity cannot leave the range a basket holds (element 02 RULE-4).
     *
     * <p>{@code HANDOVER_STALE} is the checkout slice's own refusal, and no element-07 code names it: it reaches the wire as
     * element 11 §4's {@code 409} carrying both revisions, so the advice maps it instead of borrowing
     * {@code CONCURRENT_MODIFICATION} — that code is the basket's own lost race, and the client retries it (D62).
     *
     * <p>The checkout slice widens this same enum instead of declaring a second one, because one unchecked type per service is
     * the whole mechanism ({@code error.single-per-context}). {@code CHECKOUT_FROZEN} sits beside {@code HANDOVER_STALE} as the
     * intake path's second typed refusal and invents no status of its own, because no checkout route carries a handover (checkout
     * element 03 RULE-13, D29, D30). The rest are the twelve codes checkout element 11 §Error advice maps to a status, plus
     * {@code CRM_UNAVAILABLE} — the CRM port's one refusal, which never reaches the wire because every caller keeps going
     * (checkout element 13 §Port).
     *
     * <p>{@code CHECKOUT_NOT_READY} is deliberately absent: the guard raises no error at all (checkout element 10 rule 5), so the
     * refusing handler renders that refusal from the verdict it already holds. {@code ORDER_INCOMPLETE} and
     * {@code ORDER_LINE_DUPLICATE} answer nothing either: they are the order composition's own preconditions (checkout element 06
     * RULE-4, RULE-6), refused before an order exists, so a reached one is a defect. The reason markers these refusals carry stay
     * strings on the wire — a client branches on them inside a body, and never instead of the error the same body names (checkout
     * elements 09 and 10 §Reason codes). Two codes double as element 10's own reason strings, {@code DELIVERY_METHOD_NOT_FEASIBLE}
     * and {@code INVOICING_DATA_INCOMPLETE}, and deliberately: one name for the fact on both paths, the refusal and the verdict.
     *
     * <p>The browsing slice adds three of its own and borrows {@code OFFER_NOT_FOUND}, which is why that template names no slice: the
     * basket refuses an add for an offer the provider no longer sells, the offer page refuses a read of an offer nobody sells, and both
     * answer the same code because both answer the same fact — there is no such offer (element 12 RULE-3). {@code PAGE_OUT_OF_RANGE}
     * and {@code NO_RESULTS} are the two read refusals element 05 states (RULE-1, RULE-3), and {@code QUERY_REQUIRED} the one element
     * 11 states for a search with no text (RULE-3): a read that cannot answer is a named error under its URL, never an empty
     * {@code 200}.
     */
    public enum Error {
        QUANTITY_NOT_POSITIVE("quantity must be at least 1, got %s"),
        QUANTITY_OUT_OF_RANGE("quantity %s cannot grow by %s without leaving the range a basket holds"),
        CURRENCY_MISMATCH("cannot use %s where %s is expected, no conversion between currencies exists"),
        AMOUNT_NEGATIVE("amount %s is negative, a discount is a positive amount of kind discount"),
        AMOUNT_WOULD_BE_NEGATIVE("subtracting %s from %s %s would be negative, an amount never is"),
        AMOUNT_KIND_MISMATCH("cannot combine a %s amount with a %s amount, a discount is subtracted not added"),
        AMOUNT_OUT_OF_RANGE("the amount %s cannot be expressed in the fine unit of %s"),
        CURRENCY_UNSUPPORTED("%s is not an ISO-4217 currency with a decimal scale, it cannot carry an amount"),
        BASKET_NOT_FOUND("no basket %s"),
        OFFER_NOT_FOUND("no offer %s"),
        OFFER_UNAVAILABLE("offer %s is unavailable, its quantity cannot change"),
        NOTHING_SELECTED("nothing is selected in basket %s, there is nothing to hand over"),
        BLOCKED_BY_ITEMS("basket %s cannot be handed over, blocked by %s"),
        BASKET_INACTIVE("basket %s is %s, only an active basket changes"),
        CONCURRENT_MODIFICATION("basket %s was changed by someone else"),
        HANDOVER_STALE("basket %s handed over revision %s, checkout already holds %s"),

        /**
         * A handover reached a checkout whose order is already frozen — {@code confirmed} or {@code ordered} — and is refused
         * before it is priced: the basket, the checkout and the state that froze it (checkout element 03 RULE-13, element 15
         * §Change list, D29).
         */
        CHECKOUT_FROZEN("basket %s was handed over while checkout %s is %s"),

        OFFER_READ_UNAVAILABLE("offer %s could not be read"),

        /**
         * No checkout was ever opened for that basket: the basket id, so a client can tell a basket it never handed over from
         * another customer's, which this refusal deliberately does not distinguish (checkout element 11 §1, D41).
         */
        CHECKOUT_NOT_FOUND("no checkout for basket %s"),

        /**
         * The checkout is {@code confirmed} or {@code ordered}, so only the read answers and both writes are refused: the basket
         * and that state (checkout element 11 §2, §3).
         */
        CHECKOUT_NOT_OPEN("checkout for basket %s is %s, only an open checkout changes"),

        /**
         * The requested method is not one of the configured, enabled entries — retired between render and confirm, or switched
         * off, never defaulted to another: the method code (checkout element 09 M1, element 04 RULE-7).
         */
        DELIVERY_METHOD_UNKNOWN("delivery method %s is not offered"),

        /**
         * The chosen method's destination is absent, of the other kind, or a point method without a point: the method code
         * (checkout element 09 M4).
         */
        DELIVERY_LOCATION_MISSING("delivery method %s needs a destination of its own kind"),

        /**
         * The content cannot travel that method, so element 09 excludes it — or a newer handover cleared a choice that no longer
         * holds: the method code and element 09's own reason string, never a re-derived verdict (checkout element 09 §Reason
         * codes, element 03 D24).
         */
        DELIVERY_METHOD_NOT_FEASIBLE("delivery method %s cannot carry this content, %s"),

        /**
         * An invoice is wanted and the buyer's name or tax id is blank: element 10's own reason strings first, then the absent
         * components, so one refusal names both what the customer must fix and which field carries it (checkout element 10 C4,
         * D37).
         */
        INVOICING_DATA_INCOMPLETE("invoicing is incomplete, %s with %s absent"),

        /**
         * The total moved between the read the customer saw and the confirm, so nobody confirms a number they never saw: element
         * 08's reported difference as one detail — the three movements, each a direction and a non-negative amount — and never a
         * rendering of them, because the transport renders what the refusal already holds (checkout element 03 RULE-5, element 08
         * §Formula).
         */
        PRICE_CHANGED("the total moved after it was rendered, the difference is %s"),

        /**
         * The payment confirmation did not answer — a timeout, an error answer, a body that does not read: what the port
         * reported, so an operator can tell it from a decline (checkout element 07 §Failure modes).
         */
        PAYMENT_UNAVAILABLE("the payment confirmation did not answer, %s"),

        /**
         * The confirmation states another amount than the re-priced total, compared in fine units: the confirmed amount and the
         * total, both as money (checkout element 07 RULE-3, D22).
         */
        PAYMENT_AMOUNT_MISMATCH("the payment confirmed %s but the total is %s"),

        /**
         * The payment port answered that the payment did not happen. A decline is the customer's own outcome, never an internal
         * failure, which is why it is not the same code as an unavailable port (checkout element 07 RULE-6, Q-07-3).
         */
        PAYMENT_DECLINED("the payment was declined"),

        /**
         * The composed order is missing a part element 06 RULE-4 requires — a line, a location, a method code, a buyer name or
         * one of the four address components: the absent path. It is a composition precondition and never a client answer: the
         * guard (element 10) and the payment confirmation refuse such a checkout first, so a reached one is our defect and the
         * advice leaves it unmapped.
         */
        ORDER_INCOMPLETE("the order is incomplete, %s is absent"),

        /**
         * Two lines name one product number, which element 06 RULE-6 refuses: the product number. A composition precondition as
         * well, and not the client's either — the handover is keyed by offer, so two offers of one product are ours to prevent
         * before fulfilment answers {@code ORDER_LINE_DUPLICATE} itself.
         */
        ORDER_LINE_DUPLICATE("the order carries two lines for product %s"),

        /**
         * Fulfilment answered a definite refusal — {@code ORDER_INCOMPLETE}, {@code ORDER_HASH_CONFLICT} or
         * {@code REQUEST_REJECTED} — so nothing was accepted and the checkout returns to {@code open}: its own code and the
         * components it names (checkout element 12 §Answers, D38).
         */
        FULFILMENT_REFUSED("fulfilment refused the order with %s, %s missing"),

        /**
         * Fulfilment did not answer or refused our credential, so the outcome is unknown and the checkout stays
         * {@code confirmed} until an identical retry: what happened, one string (checkout element 12 §Answers, D38, D45).
         */
        FULFILMENT_UNAVAILABLE("fulfilment did not answer, %s"),

        /**
         * The CRM did not answer — a timeout, an error answer, a rejected credential, a body that does not read — for one of its
         * three operations: the operation and what happened. It never reaches the wire, because the CRM holds no veto over a
         * checkout and every caller keeps going (checkout element 13 §Port, D11, D14).
         */
        CRM_UNAVAILABLE("the CRM did not answer %s, %s"),

        /**
         * A page past the last one the result set holds: the page asked for and the count, because a client cannot tell how far
         * past it went from the code alone — and the page is refused rather than clamped (element 05 RULE-1, element 10 RULE-2).
         */
        PAGE_OUT_OF_RANGE("page %s is past the last of %s pages"),

        /**
         * A facet combination the provider answered with nothing: the applied facets, so the page can offer the way back element 02
         * shows instead of an empty list (element 05 RULE-3, element 11 RULE-2).
         */
        NO_RESULTS("the query applied %s returned no results"),

        /**
         * A query with no text at all: nothing to search for, refused rather than widened to "everything" (element 11 RULE-3).
         */
        QUERY_REQUIRED("the query is required");

        private final String template;

        Error(String template) {
            this.template = template;
        }

        String format(Object... details) {
            return template.formatted(details);
        }
    }

    private final Error error;
    private final List<Object> details;

    public ShoppingException(Error error, Object... details) {
        super(error.format(details));
        this.error = error;
        this.details = Collections.unmodifiableList(Arrays.asList(details));
    }

    public ShoppingException(Error error, Throwable cause, Object... details) {
        super(error.format(details), cause);
        this.error = error;
        this.details = Collections.unmodifiableList(Arrays.asList(details));
    }

    /**
     * The error type this failure carries — the name of the constant is the reason a client branches on, so the transport
     * reads it instead of matching a message.
     *
     * @return the error type
     */
    public Error error() {
        return error;
    }

    /**
     * The domain values the error template was formatted with, so an adapter can name them on the wire without parsing the
     * message. The list is a copy: no caller may change what this failure carries.
     *
     * @return the detail values, in the order the template names them
     */
    public List<Object> details() {
        return Collections.unmodifiableList(new ArrayList<>(details));
    }
}
