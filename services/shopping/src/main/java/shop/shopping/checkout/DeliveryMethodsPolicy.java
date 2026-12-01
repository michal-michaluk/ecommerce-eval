package shop.shopping.checkout;

import shop.shopping.delivery.MethodRequest;
import shop.shopping.delivery.MethodVerdicts;

/**
 * Element 09's decision: for every offered delivery method, can it carry <em>this</em> checkout's content to <em>this</em>
 * destination? (D4, D10, D21)
 *
 * <p>It answers and never fails (element 09 §Determinism): one row per offered entry in the catalogue's configured order, each
 * either {@code feasible} or excluded with one reason code, plus — when the choice names a code the catalogue does not offer —
 * that code appended last, so the answer always carries the method element 11 §2 is being asked about. The policy never adds,
 * removes, renames or prices a method: the catalogue is element 04's ({@link DeliveryMethods}) and element 11 puts these verdicts
 * beside that catalogue's name and price, which is why <strong>no amount is read and none is answered</strong> (D16). The entry
 * type does carry the two configured amounts, because it is element 04's own entry and not a projection of it (04 §One shape);
 * {@link MethodVerdicts} carries none.
 *
 * <p>The rules, first match wins and in this order (element 09 §Decision): <strong>M1</strong> the requested code is not offered
 * — {@code METHOD_UNKNOWN}; <strong>M2</strong> a configured exclusion names this method — {@code CONTENT_NOT_ELIGIBLE};
 * <strong>M3</strong> the entry declares a content fact this content does not satisfy — {@code CONTENT_NOT_ELIGIBLE};
 * <strong>M4</strong> the row is the requested method and the destination is absent, of the other kind, or a point without its
 * point id — {@code LOCATION_REQUIRED}; <strong>M5</strong> otherwise feasible with no reason.
 *
 * <p>{@link FixtureDeliveryMethodsPolicy} is the increment's one adapter (D4, D10): the rules live here, and the only thing
 * configuration adds is the per-method exclusion M2 reads. A code configured {@code enabled: false} never reaches this
 * decision — {@link DeliveryMethods#methods()} omits it — so it is answered by M1, one code for one situation (RULE-7).
 */
interface DeliveryMethodsPolicy {

    /**
     * Decides every offered method for one content and one destination.
     *
     * @param request the catalogue, the content and the choice — everything the decision reads (element 09 §Interface)
     * @return the ordered verdicts: one row per offered entry in configured order, then the requested-but-unoffered code, if any
     */
    MethodVerdicts decide(MethodRequest request);
}
