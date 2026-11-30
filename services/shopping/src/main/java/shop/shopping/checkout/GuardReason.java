package shop.shopping.checkout;

import java.util.List;

/**
 * Element 10's five refusal codes, in the order element 11 §Guard reason codes fixes — the page's order, C1 → C5, and the wire's
 * order at once, so one list serves the render and the payload (G13, G15).
 *
 * <p>They are plain strings, never a sentence and never an object: a refusal carries {@code reasons[]} as an array of strings,
 * the client branches on them and the copy is element 01's (element 11 §Guard reason codes, D37). One code per condition, no code
 * a superset of another — so a list never needs de-duplicating and a customer never fixes two things reported as one (element 10
 * §Reason codes).
 *
 * <p>The guard answers no {@code *_MISSING} marker at all: the code names the condition and {@code missing[]} names the field
 * (D37, {@link GuardVerdict}).
 */
final class GuardReason {

    /** C1 — no method is chosen, so there is no delivery to judge (element 04 RULE-10, D21). */
    static final String DELIVERY_NOT_CHOSEN = "DELIVERY_NOT_CHOSEN";

    /** C2 — the chosen method cannot carry this content to this destination (element 09 M2–M4, D24). */
    static final String DELIVERY_METHOD_NOT_FEASIBLE = "DELIVERY_METHOD_NOT_FEASIBLE";

    /** C3 — the recipient is absent, or one of its six components is blank; {@code missing[]} names which (D37). */
    static final String RECIPIENT_MISSING = "RECIPIENT_MISSING";

    /** C4 — an invoice is wanted and its company name or tax id is blank; {@code missing[]} names which (D37). */
    static final String INVOICING_DATA_INCOMPLETE = "INVOICING_DATA_INCOMPLETE";

    /** C5 — a line carries no catalogue details or is not for sale, so no order line can be composed (element 08 RULE-3/RULE-4). */
    static final String OFFER_DETAILS_MISSING = "OFFER_DETAILS_MISSING";

    /** The five codes in evaluation and wire order — the one order a refusal lists them in, whatever the page renders (G15). */
    static final List<String> ALL = List.of(
            DELIVERY_NOT_CHOSEN,
            DELIVERY_METHOD_NOT_FEASIBLE,
            RECIPIENT_MISSING,
            INVOICING_DATA_INCOMPLETE,
            OFFER_DETAILS_MISSING);

    private GuardReason() {
    }
}
