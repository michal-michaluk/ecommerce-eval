package shop.shopping.error;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class ShoppingException extends RuntimeException {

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

        CHECKOUT_FROZEN("basket %s was handed over while checkout %s is %s"),

        OFFER_READ_UNAVAILABLE("offer %s could not be read"),

        CHECKOUT_NOT_FOUND("no checkout for basket %s"),

        CHECKOUT_NOT_OPEN("checkout for basket %s is %s, only an open checkout changes"),

        DELIVERY_METHOD_UNKNOWN("delivery method %s is not offered"),

        DELIVERY_LOCATION_MISSING("delivery method %s needs a destination of its own kind"),

        DELIVERY_METHOD_NOT_FEASIBLE("delivery method %s cannot carry this content, %s"),

        INVOICING_DATA_INCOMPLETE("invoicing is incomplete, %s with %s absent"),

        PRICE_CHANGED("the total moved after it was rendered, the difference is %s"),

        PAYMENT_UNAVAILABLE("the payment confirmation did not answer, %s"),

        PAYMENT_AMOUNT_MISMATCH("the payment confirmed %s but the total is %s"),

        PAYMENT_DECLINED("the payment was declined"),

        ORDER_INCOMPLETE("the order is incomplete, %s is absent"),

        ORDER_LINE_DUPLICATE("the order carries two lines for product %s"),

        FULFILMENT_REFUSED("fulfilment refused the order with %s, %s missing"),

        FULFILMENT_UNAVAILABLE("fulfilment did not answer, %s"),

        CRM_UNAVAILABLE("the CRM did not answer %s, %s"),

        PAGE_OUT_OF_RANGE("page %s is past the last of %s pages"),

        NO_RESULTS("the query applied %s returned no results"),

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

    public Error error() {
        return error;
    }

    public List<Object> details() {
        return Collections.unmodifiableList(new ArrayList<>(details));
    }
}
