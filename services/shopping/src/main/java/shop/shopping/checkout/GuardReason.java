package shop.shopping.checkout;

import java.util.List;

final class GuardReason {

    static final String DELIVERY_NOT_CHOSEN = "DELIVERY_NOT_CHOSEN";

    static final String DELIVERY_METHOD_NOT_FEASIBLE = "DELIVERY_METHOD_NOT_FEASIBLE";

    static final String RECIPIENT_MISSING = "RECIPIENT_MISSING";

    static final String INVOICING_DATA_INCOMPLETE = "INVOICING_DATA_INCOMPLETE";

    static final String OFFER_DETAILS_MISSING = "OFFER_DETAILS_MISSING";

    static final List<String> ALL = List.of(
            DELIVERY_NOT_CHOSEN,
            DELIVERY_METHOD_NOT_FEASIBLE,
            RECIPIENT_MISSING,
            INVOICING_DATA_INCOMPLETE,
            OFFER_DETAILS_MISSING);

    private GuardReason() {
    }
}
