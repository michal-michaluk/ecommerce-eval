package shop.shopping.checkout;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import shop.shopping.delivery.DeliveryMethod;
import shop.shopping.delivery.DeliveryMethodKind;
import shop.shopping.delivery.MethodRequest;
import shop.shopping.delivery.MethodVerdict;
import shop.shopping.delivery.MethodVerdicts;

/**
 * Element 09's one adapter in this increment (D4, D10): the rule table over a catalogue, a content and a choice, plus the
 * <strong>per-method exclusion</strong> a deployment configures.
 *
 * <p>It reads exactly one configuration block and nothing else — {@code checkout.delivery.policy.fixture}, one optional entry per
 * <em>offered</em> code:
 *
 * <pre>
 * checkout.delivery.policy.fixture:
 *   AUTOMAT_PACZKOWY: excluded:CONTENT_NOT_ELIGIBLE
 * </pre>
 *
 * <p>The only admitted value is {@code excluded:CONTENT_NOT_ELIGIBLE}, the code M2 answers with; {@code feasible} needs no entry
 * (M5 is the default) and the other two codes are M1's and M4's, so configuring one is refused while the bean is created instead
 * of silently producing a verdict no rule computed (§The fixture, item 2). No entry means M3/M4/M5 decide, and the shipped
 * configuration carries none — so with the catalogue's own empty {@code eligibility.content} every offered method is feasible for
 * every content (Q10, §The fixture, item 3). An entry naming a code the catalogue does not offer is ignored, because M1 already
 * answers for it.
 *
 * <p>It reads no content, no location and no price besides the facts the rules state: the exclusion is a per-method constant
 * table and everything else comes from the request. Same request, same verdicts — no clock, no randomness, no I/O (§Determinism).
 */
final class FixtureDeliveryMethodsPolicy implements DeliveryMethodsPolicy {

    private static final String EXCLUDED_CONTENT_NOT_ELIGIBLE = "excluded:CONTENT_NOT_ELIGIBLE";

    private final Map<String, String> exclusions;

    /**
     * The adapter a deployment's block states.
     *
     * @param configured one optional entry per offered method code, absent when the deployment excludes nothing
     */
    FixtureDeliveryMethodsPolicy(Map<String, String> configured) {
        this.exclusions = admitted(configured);
    }

    @Override
    public MethodVerdicts decide(MethodRequest request) {
        List<MethodVerdict> rows = new ArrayList<>(request.catalogue().stream()
                .map(method -> verdictOf(method, request))
                .toList());
        request.requested()
                .map(MethodRequest.Requested::methodCode)
                .filter(methodCode -> !request.offers(methodCode))
                .map(methodCode -> MethodVerdict.excluded(methodCode, MethodVerdict.METHOD_UNKNOWN))
                .ifPresent(rows::add);
        return new MethodVerdicts(rows);
    }

    /**
     * One offered entry, M2 before M3 before M4 before M5 — the order the refusal must follow, so configuration answers before a
     * rule and a content refusal answers before a destination one (element 09 §Decision).
     */
    private MethodVerdict verdictOf(DeliveryMethod method, MethodRequest request) {
        if (excludedByConfiguration(method)) {
            return MethodVerdict.excluded(method.code(), MethodVerdict.CONTENT_NOT_ELIGIBLE);
        }
        if (declaresAnUnmetContentFact(method, request)) {
            return MethodVerdict.excluded(method.code(), MethodVerdict.CONTENT_NOT_ELIGIBLE);
        }
        if (refusesTheDestination(method, request)) {
            return MethodVerdict.excluded(method.code(), MethodVerdict.LOCATION_REQUIRED);
        }
        return MethodVerdict.feasible(method.code());
    }

    /** M2 — the configured exclusion this method carries, if any (§The fixture, item 1). */
    private boolean excludedByConfiguration(DeliveryMethod method) {
        return exclusions.containsKey(method.code());
    }

    /**
     * M3 — the entry declares content facts it admits and a content line states one of them as unmet.
     *
     * <p>Only a fact a line <strong>states</strong> is compared, and only a stated {@code false} excludes the method
     * ({@link MethodRequest.ContentLine#contentFacts()}): a line that states no fact cannot trigger M3, so no entry's
     * {@code eligibility.content} can exclude a content that carries none (element 09 §Variants' fallback, I13). Declaring a fact
     * therefore costs nothing until a product-side rule states it per line, which is the plug point Q10 leaves open — the
     * comparison below is the whole of it.
     */
    private static boolean declaresAnUnmetContentFact(DeliveryMethod method, MethodRequest request) {
        return request.content().stream()
                .flatMap(line -> line.contentFacts().entrySet().stream())
                .anyMatch(stated -> Boolean.FALSE.equals(stated.getValue())
                        && method.eligibilityContent().contains(stated.getKey()));
    }

    /**
     * M4 — the row is the requested method and its destination disagrees: none, another kind, or a point without an id. A method
     * the customer did not choose is never judged on a destination, so rendering the list before anything is chosen greys nothing
     * for want of a point.
     */
    private static boolean refusesTheDestination(DeliveryMethod method, MethodRequest request) {
        return request.requested()
                .filter(chosen -> chosen.methodCode().equals(method.code()))
                .filter(chosen -> !fits(method, chosen.location()))
                .isPresent();
    }

    private static boolean fits(DeliveryMethod method, MethodRequest.Location location) {
        return location != null
                && location.kind() == method.kind()
                && (method.kind() != DeliveryMethodKind.point || stated(location.pointId()));
    }

    private static boolean stated(String pointId) {
        return pointId != null && !pointId.isBlank();
    }

    /** The configured block, refusing every value but the one exclusion this fixture admits (§The fixture, item 2). */
    private static Map<String, String> admitted(Map<String, String> configured) {
        Map<String, String> exclusions = new LinkedHashMap<>();
        if (configured != null) {
            configured.forEach((methodCode, verdict) -> exclusions.put(statedCode(methodCode),
                    admittedVerdict(verdict, methodCode)));
        }
        return Map.copyOf(exclusions);
    }

    private static String statedCode(String methodCode) {
        if (methodCode == null || methodCode.isBlank()) {
            throw new IllegalArgumentException("checkout.delivery.policy.fixture states no method code");
        }
        return methodCode;
    }

    private static String admittedVerdict(String verdict, String methodCode) {
        if (!EXCLUDED_CONTENT_NOT_ELIGIBLE.equals(verdict)) {
            throw new IllegalArgumentException("checkout.delivery.policy.fixture states " + verdict + " for " + methodCode
                    + "; the only admitted value is " + EXCLUDED_CONTENT_NOT_ELIGIBLE);
        }
        return MethodVerdict.CONTENT_NOT_ELIGIBLE;
    }
}
