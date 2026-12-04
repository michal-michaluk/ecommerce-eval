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

final class FixtureDeliveryMethodsPolicy implements DeliveryMethodsPolicy {

    private static final String EXCLUDED_CONTENT_NOT_ELIGIBLE = "excluded:CONTENT_NOT_ELIGIBLE";

    private final Map<String, String> exclusions;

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

    private boolean excludedByConfiguration(DeliveryMethod method) {
        return exclusions.containsKey(method.code());
    }

    private static boolean declaresAnUnmetContentFact(DeliveryMethod method, MethodRequest request) {
        return request.content().stream()
                .flatMap(line -> line.contentFacts().entrySet().stream())
                .anyMatch(stated -> Boolean.FALSE.equals(stated.getValue())
                        && method.eligibilityContent().contains(stated.getKey()));
    }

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
